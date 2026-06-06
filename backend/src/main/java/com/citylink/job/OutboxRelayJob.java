package com.citylink.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.citylink.mapper.OutboxEventMapper;
import com.citylink.message.EventProducer;
import com.citylink.model.Entity;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelayJob {
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final OutboxEventMapper outbox;
    private final EventProducer events;
    private final ObjectMapper objectMapper;

    public OutboxRelayJob(OutboxEventMapper outbox, EventProducer events, ObjectMapper objectMapper) {
        this.outbox = outbox;
        this.events = events;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelay = 5000)
    public void relay() {
        List<Entity.OutboxEvent> rows = outbox.selectList(new LambdaQueryWrapper<Entity.OutboxEvent>()
                .eq(Entity.OutboxEvent::getStatus, "NEW")
                .and(w -> w.isNull(Entity.OutboxEvent::getNextRetryAt)
                        .or().lt(Entity.OutboxEvent::getNextRetryAt, LocalDateTime.now()))
                .last("limit 50"));
        for (Entity.OutboxEvent row : rows) {
            try {
                Map<String, Object> payload = objectMapper.readValue(row.getPayload(), MAP);
                events.send(row.getTopicName(), row.getMessageKey(), row.getAggregateType(), payload)
                        .get(1, TimeUnit.SECONDS);
                outbox.update(null, new LambdaUpdateWrapper<Entity.OutboxEvent>()
                        .eq(Entity.OutboxEvent::getId, row.getId())
                        .set(Entity.OutboxEvent::getStatus, "SENT")
                        .set(Entity.OutboxEvent::getUpdatedAt, LocalDateTime.now()));
            } catch (Exception ex) {
                outbox.update(null, new LambdaUpdateWrapper<Entity.OutboxEvent>()
                        .eq(Entity.OutboxEvent::getId, row.getId())
                        .setSql("retry_count = retry_count + 1")
                        .set(Entity.OutboxEvent::getNextRetryAt, LocalDateTime.now().plusSeconds(10))
                        .set(Entity.OutboxEvent::getUpdatedAt, LocalDateTime.now()));
            }
        }
    }
}
