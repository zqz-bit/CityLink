package com.citylink.social;

import com.citylink.message.EventProducer;
import com.citylink.message.KafkaTopics;
import com.citylink.model.Dto;
import java.time.LocalDateTime;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
public class StoryFanoutConsumer {
    private final EventProducer events;
    private final SocialService social;

    public StoryFanoutConsumer(EventProducer events, SocialService social) {
        this.events = events;
        this.social = social;
    }

    @KafkaListener(topics = KafkaTopics.STORY_PUBLISHED, groupId = "citylink-feed-fanout")
    public void storyPublished(ConsumerRecord<String, String> record, Acknowledgment ack) {
        Dto.EventEnvelope envelope = events.parse(record.value());
        long authorId = ((Number) envelope.payload().get("authorId")).longValue();
        long storyId = ((Number) envelope.payload().get("storyId")).longValue();
        social.fanoutStory(authorId, storyId, LocalDateTime.now());
        ack.acknowledge();
    }
}
