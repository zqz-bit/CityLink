package com.citylink.social;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citylink.common.IdGenerator;
import com.citylink.mapper.ExperienceStoryMapper;
import com.citylink.mapper.FollowConnectionMapper;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SocialService {
    private final FollowConnectionMapper follows;
    private final ExperienceStoryMapper stories;
    private final StringRedisTemplate redis;
    private final IdGenerator ids;

    public SocialService(FollowConnectionMapper follows, ExperienceStoryMapper stories, StringRedisTemplate redis,
            IdGenerator ids) {
        this.follows = follows;
        this.stories = stories;
        this.redis = redis;
        this.ids = ids;
    }

    @Transactional
    public Map<String, Object> follow(long userId, Dto.FollowRequest request) {
        String targetType = normalizeTargetType(request.targetType());
        Entity.FollowConnection follow = new Entity.FollowConnection();
        follow.setId(ids.nextId());
        follow.setFollowerId(userId);
        follow.setTargetId(request.targetId());
        follow.setTargetType(targetType);
        follow.setCreatedAt(LocalDateTime.now());
        try {
            follows.insert(follow);
        } catch (DuplicateKeyException ignored) {
        }
        redis.opsForSet().add("follow:user:" + userId, targetType + ":" + request.targetId());
        redis.opsForSet().add("fans:target:" + targetType + ":" + request.targetId(), Long.toString(userId));
        return Map.of("followed", true);
    }

    @Transactional
    public Map<String, Object> unfollow(long userId, Dto.FollowRequest request) {
        String targetType = normalizeTargetType(request.targetType());
        follows.delete(new LambdaQueryWrapper<Entity.FollowConnection>()
                .eq(Entity.FollowConnection::getFollowerId, userId)
                .eq(Entity.FollowConnection::getTargetId, request.targetId())
                .eq(Entity.FollowConnection::getTargetType, targetType));
        redis.opsForSet().remove("follow:user:" + userId, targetType + ":" + request.targetId());
        redis.opsForSet().remove("fans:target:" + targetType + ":" + request.targetId(), Long.toString(userId));
        return Map.of("followed", false);
    }

    public Set<String> commonFollows(long userId, long targetUserId) {
        Set<String> result = redis.opsForSet().intersect("follow:user:" + userId, "follow:user:" + targetUserId);
        return result == null ? Set.of() : result;
    }

    public List<Dto.FeedItem> feed(long userId, Double lastScore, int pageSize) {
        String key = "feed:inbox:" + userId;
        double max = lastScore == null ? Double.MAX_VALUE : lastScore - 0.001d;
        Set<String> ids = redis.opsForZSet().reverseRangeByScore(key, 0, max, 0, Math.max(1, pageSize));
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Dto.FeedItem> items = new ArrayList<>();
        for (String id : ids) {
            Entity.ExperienceStory story = stories.selectById(Long.parseLong(id));
            if (story != null && "PUBLISHED".equals(story.getStatus())) {
                items.add(new Dto.FeedItem(story.getId(), story.getAuthorId(), story.getTitle(), story.getContent(),
                        story.getCreatedAt()));
            }
        }
        return items;
    }

    public void fanoutStory(long authorId, long storyId, LocalDateTime createdAt) {
        Set<String> fans = redis.opsForSet().members("fans:target:USER:" + authorId);
        if (fans == null || fans.isEmpty()) {
            return;
        }
        double score = createdAt == null ? System.currentTimeMillis() : createdAt.atZone(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli();
        for (String fan : fans) {
            redis.opsForZSet().add("feed:inbox:" + fan, Long.toString(storyId), score);
            redis.expire("feed:inbox:" + fan, java.time.Duration.ofDays(30));
        }
    }

    private String normalizeTargetType(String value) {
        if (value == null || value.isBlank()) {
            return "USER";
        }
        return value.trim().toUpperCase();
    }
}
