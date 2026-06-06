package com.citylink.ai;

import com.citylink.message.EventProducer;
import com.citylink.message.KafkaTopics;
import com.citylink.model.Dto;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
public class AiTaskConsumer {
    private final EventProducer events;
    private final AiService ai;

    public AiTaskConsumer(EventProducer events, AiService ai) {
        this.events = events;
        this.ai = ai;
    }

    @KafkaListener(topics = KafkaTopics.AI_TASK_REQUESTED, groupId = "citylink-ai-worker")
    public void requested(ConsumerRecord<String, String> record, Acknowledgment ack) {
        Dto.EventEnvelope envelope = events.parse(record.value());
        ai.processTask(String.valueOf(envelope.payload().get("taskNo")));
        ack.acknowledge();
    }
}
