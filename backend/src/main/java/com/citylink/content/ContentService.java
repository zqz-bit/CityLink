package com.citylink.content;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.citylink.common.BusinessException;
import com.citylink.common.IdGenerator;
import com.citylink.common.RedisRateLimiter;
import com.citylink.mapper.ExperienceStoryMapper;
import com.citylink.mapper.StoryCommentMapper;
import com.citylink.mapper.StoryLikeRecordMapper;
import com.citylink.message.EventProducer;
import com.citylink.message.KafkaTopics;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ContentService {
    private final ExperienceStoryMapper stories;
    private final StoryCommentMapper comments;
    private final StoryLikeRecordMapper likes;
    private final EventProducer events;
    private final RedisRateLimiter limiter;
    private final IdGenerator ids;
    private final ObjectMapper objectMapper;

    public ContentService(
            ExperienceStoryMapper stories,
            StoryCommentMapper comments,
            StoryLikeRecordMapper likes,
            EventProducer events,
            RedisRateLimiter limiter,
            IdGenerator ids,
            ObjectMapper objectMapper) {
        this.stories = stories;
        this.comments = comments;
        this.likes = likes;
        this.events = events;
        this.limiter = limiter;
        this.ids = ids;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Entity.ExperienceStory publish(long authorId, Dto.StoryCreateRequest request) {
        if (!limiter.allow("rate:story:publish:" + authorId, 3, Duration.ofMinutes(1))) {
            throw new BusinessException("RATE_LIMITED", "story publish rate exceeded");
        }
        LocalDateTime now = LocalDateTime.now();
        Entity.ExperienceStory story = new Entity.ExperienceStory();
        story.setId(ids.nextId());
        story.setAuthorId(authorId);
        story.setVenueId(request.venueId());
        story.setTitle(request.title());
        story.setContent(stripUnsafe(request.content()));
        story.setImages(toJson(request.images() == null ? List.of() : request.images()));
        story.setStatus("PUBLISHED");
        story.setLikeCount(0);
        story.setCommentCount(0);
        story.setViewCount(0);
        story.setCreatedAt(now);
        story.setUpdatedAt(now);
        stories.insert(story);
        events.send(KafkaTopics.STORY_PUBLISHED, Long.toString(authorId), KafkaTopics.STORY_PUBLISHED,
                Map.of("storyId", story.getId(), "authorId", authorId));
        return story;
    }

    public Entity.ExperienceStory detail(long storyId) {
        Entity.ExperienceStory story = stories.selectById(storyId);
        if (story == null || !"PUBLISHED".equals(story.getStatus())) {
            throw new BusinessException("NOT_FOUND", "story not found");
        }
        stories.update(null, new LambdaUpdateWrapper<Entity.ExperienceStory>()
                .eq(Entity.ExperienceStory::getId, storyId)
                .setSql("view_count = view_count + 1"));
        return story;
    }

    @Transactional
    public Map<String, Object> toggleLike(long userId, long storyId) {
        Entity.StoryLikeRecord existing = likes.selectOne(new LambdaQueryWrapper<Entity.StoryLikeRecord>()
                .eq(Entity.StoryLikeRecord::getStoryId, storyId)
                .eq(Entity.StoryLikeRecord::getUserId, userId));
        if (existing != null) {
            likes.deleteById(existing.getId());
            stories.update(null, new LambdaUpdateWrapper<Entity.ExperienceStory>()
                    .eq(Entity.ExperienceStory::getId, storyId)
                    .gt(Entity.ExperienceStory::getLikeCount, 0)
                    .setSql("like_count = like_count - 1"));
            return Map.of("liked", false);
        }
        Entity.StoryLikeRecord record = new Entity.StoryLikeRecord();
        record.setId(ids.nextId());
        record.setStoryId(storyId);
        record.setUserId(userId);
        record.setCreatedAt(LocalDateTime.now());
        try {
            likes.insert(record);
            stories.update(null, new LambdaUpdateWrapper<Entity.ExperienceStory>()
                    .eq(Entity.ExperienceStory::getId, storyId)
                    .setSql("like_count = like_count + 1"));
        } catch (DuplicateKeyException ignored) {
        }
        return Map.of("liked", true);
    }

    @Transactional
    public Entity.StoryComment comment(long userId, long storyId, Dto.CommentCreateRequest request) {
        Entity.StoryComment comment = new Entity.StoryComment();
        comment.setId(ids.nextId());
        comment.setStoryId(storyId);
        comment.setUserId(userId);
        comment.setParentId(request.parentId());
        comment.setContent(stripUnsafe(request.content()));
        comment.setStatus("VISIBLE");
        comment.setCreatedAt(LocalDateTime.now());
        comments.insert(comment);
        stories.update(null, new LambdaUpdateWrapper<Entity.ExperienceStory>()
                .eq(Entity.ExperienceStory::getId, storyId)
                .setSql("comment_count = comment_count + 1"));
        return comment;
    }

    private String stripUnsafe(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("<script", "&lt;script").replace("</script>", "&lt;/script&gt;");
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalArgumentException(ex);
        }
    }
}
