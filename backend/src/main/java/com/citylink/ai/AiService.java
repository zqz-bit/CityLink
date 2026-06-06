package com.citylink.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citylink.common.BusinessException;
import com.citylink.common.Hashing;
import com.citylink.common.IdGenerator;
import com.citylink.config.AppProperties;
import com.citylink.mapper.AiTaskMapper;
import com.citylink.mapper.AiUsageRecordMapper;
import com.citylink.mapper.ExperienceStoryMapper;
import com.citylink.message.EventProducer;
import com.citylink.message.KafkaTopics;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiService {
    private final AiClient client;
    private final AiTaskMapper tasks;
    private final AiUsageRecordMapper usageRecords;
    private final ExperienceStoryMapper stories;
    private final StringRedisTemplate redis;
    private final EventProducer events;
    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final IdGenerator ids;

    public AiService(
            AiClient client,
            AiTaskMapper tasks,
            AiUsageRecordMapper usageRecords,
            ExperienceStoryMapper stories,
            StringRedisTemplate redis,
            EventProducer events,
            AppProperties properties,
            ObjectMapper objectMapper,
            IdGenerator ids) {
        this.client = client;
        this.tasks = tasks;
        this.usageRecords = usageRecords;
        this.stories = stories;
        this.redis = redis;
        this.events = events;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.ids = ids;
    }

    @Transactional
    public Dto.AiResult submitTripPlan(long userId, Dto.TripPlanRequest request) {
        checkQuota(userId);
        String input = toJson(request);
        String hash = Hashing.sha256(input);
        String taskNo = ids.nextCode("AI");
        Entity.AiTask task = new Entity.AiTask();
        LocalDateTime now = LocalDateTime.now();
        task.setId(ids.nextId());
        task.setTaskNo(taskNo);
        task.setUserId(userId);
        task.setTaskType("TRIP_PLAN");
        task.setInputHash(hash);
        task.setInputJson(input);
        task.setStatus("PROCESSING");
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        tasks.insert(task);
        events.send(KafkaTopics.AI_TASK_REQUESTED, taskNo, KafkaTopics.AI_TASK_REQUESTED,
                Map.of("taskNo", taskNo, "userId", userId));
        return new Dto.AiResult(taskNo, "PROCESSING", null);
    }

    public Dto.AiResult campaignCopy(long userId, Dto.CampaignCopyRequest request) {
        checkQuota(userId);
        String prompt = "Generate CityLink merchant campaign copy for venue " + request.venueId()
                + ", type=" + request.campaignType() + ", points=" + request.sellingPoints();
        String text = cached("CAMPAIGN_COPY", prompt);
        recordUsage(userId, "CAMPAIGN_COPY");
        return new Dto.AiResult(null, "COMPLETED", Map.of("copy", text));
    }

    public Dto.AiResult storySummary(long userId, long storyId) {
        checkQuota(userId);
        Entity.ExperienceStory story = stories.selectById(storyId);
        if (story == null) {
            throw new BusinessException("NOT_FOUND", "story not found");
        }
        String prompt = "Summarize this CityLink story in 80 Chinese characters: " + story.getTitle() + "\n"
                + story.getContent();
        String text = cached("STORY_SUMMARY", prompt);
        recordUsage(userId, "STORY_SUMMARY");
        return new Dto.AiResult(null, "COMPLETED", Map.of("summary", text));
    }

    @Transactional
    public void processTask(String taskNo) {
        Entity.AiTask task = tasks.selectOne(new LambdaQueryWrapper<Entity.AiTask>()
                .eq(Entity.AiTask::getTaskNo, taskNo));
        if (task == null || !"PROCESSING".equals(task.getStatus())) {
            return;
        }
        try {
            String result = cached(task.getTaskType(), "Create a city trip plan from JSON: " + task.getInputJson());
            task.setResultJson(toJson(Map.of("text", result)));
            task.setStatus("COMPLETED");
            task.setUpdatedAt(LocalDateTime.now());
            tasks.updateById(task);
            recordUsage(task.getUserId(), task.getTaskType());
            events.send(KafkaTopics.AI_TASK_COMPLETED, taskNo, KafkaTopics.AI_TASK_COMPLETED,
                    Map.of("taskNo", taskNo, "userId", task.getUserId()));
        } catch (Exception ex) {
            task.setStatus("FAILED");
            task.setErrorMessage(ex.getMessage());
            task.setUpdatedAt(LocalDateTime.now());
            tasks.updateById(task);
        }
    }

    public Entity.AiTask task(long userId, String taskNo) {
        Entity.AiTask task = tasks.selectOne(new LambdaQueryWrapper<Entity.AiTask>()
                .eq(Entity.AiTask::getTaskNo, taskNo)
                .eq(Entity.AiTask::getUserId, userId));
        if (task == null) {
            throw new BusinessException("NOT_FOUND", "ai task not found");
        }
        return task;
    }

    private String cached(String taskType, String prompt) {
        String hash = Hashing.sha256(prompt);
        String key = "ai:cache:" + taskType + ":" + hash;
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            return cached;
        }
        String result = client.generate(taskType, prompt);
        redis.opsForValue().set(key, result, Duration.ofDays(3));
        return result;
    }

    private void checkQuota(long userId) {
        String key = "ai:quota:" + userId + ":" + DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now());
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1) {
            redis.expire(key, Duration.ofDays(2));
        }
        if (count != null && count > properties.ai().dailyQuota()) {
            throw new BusinessException("AI_QUOTA_EXCEEDED", "daily AI quota exceeded");
        }
    }

    private void recordUsage(long userId, String taskType) {
        Entity.AiUsageRecord usage = new Entity.AiUsageRecord();
        usage.setId(ids.nextId());
        usage.setUserId(userId);
        usage.setTaskType(taskType);
        usage.setPromptTokens(0);
        usage.setCompletionTokens(0);
        usage.setCostAmount(BigDecimal.ZERO);
        usage.setCreatedAt(LocalDateTime.now());
        usageRecords.insert(usage);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalArgumentException(ex);
        }
    }
}
