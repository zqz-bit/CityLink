package com.citylink.order;

import com.citylink.message.EventProducer;
import com.citylink.message.KafkaTopics;
import com.citylink.model.Dto;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
public class OrderEventConsumer {
    private final EventProducer events;
    private final OrderService orders;

    public OrderEventConsumer(EventProducer events, OrderService orders) {
        this.events = events;
        this.orders = orders;
    }

    @KafkaListener(topics = KafkaTopics.FLASH_CLAIM_ACCEPTED, groupId = "citylink-order")
    public void claimAccepted(ConsumerRecord<String, String> record, Acknowledgment ack) {
        Dto.EventEnvelope envelope = events.parse(record.value());
        orders.createOrderFromClaim(envelope, record.topic(), record.key());
        ack.acknowledge();
    }
}
