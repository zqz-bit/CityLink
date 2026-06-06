package com.citylink.message;

import com.citylink.common.IdGenerator;
import com.citylink.common.TraceIds;
import com.citylink.model.Dto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class EventProducer {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final IdGenerator ids;

    public EventProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper, IdGenerator ids) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.ids = ids;
    }

    public CompletableFuture<Void> send(String topic, String key, String eventType, Map<String, Object> payload) {
        Dto.EventEnvelope envelope = new Dto.EventEnvelope(
                ids.nextCode("EVT"),
                eventType,
                1,
                Instant.now().toString(),
                TraceIds.current(),
                "citylink-server",
                payload);
        try {
            String value = objectMapper.writeValueAsString(envelope);
            return kafkaTemplate.send(topic, key, value).thenApply(result -> null);
        } catch (JsonProcessingException ex) {
            return CompletableFuture.failedFuture(ex);
        }
    }

    public Dto.EventEnvelope parse(String json) {
        try {
            return objectMapper.readValue(json, Dto.EventEnvelope.class);
        } catch (Exception ex) {
            throw new IllegalArgumentException("invalid event envelope", ex);
        }
    }

    public String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException(ex);
        }
    }
}
