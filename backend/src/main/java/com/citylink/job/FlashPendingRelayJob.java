package com.citylink.job;

import com.citylink.message.EventProducer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FlashPendingRelayJob {
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final EventProducer events;

    public FlashPendingRelayJob(StringRedisTemplate redis, ObjectMapper objectMapper, EventProducer events) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.events = events;
    }

    @Scheduled(fixedDelay = 3000)
    public void relay() {
        Set<String> payloads = redis.opsForZSet().rangeByScore("flash:pending:zset", 0, System.currentTimeMillis(), 0, 50);
        if (payloads == null || payloads.isEmpty()) {
            return;
        }
        for (String json : payloads) {
            try {
                Map<String, Object> pending = objectMapper.readValue(json, MAP);
                @SuppressWarnings("unchecked")
                Map<String, Object> payload = (Map<String, Object>) pending.get("payload");
                events.send(String.valueOf(pending.get("topic")), String.valueOf(pending.get("key")),
                                String.valueOf(pending.get("eventType")), payload)
                        .get(800, TimeUnit.MILLISECONDS);
                redis.opsForZSet().remove("flash:pending:zset", json);
            } catch (Exception ignored) {
                redis.opsForZSet().incrementScore("flash:pending:zset", json, Duration.ofSeconds(5).toMillis());
            }
        }
    }
}
