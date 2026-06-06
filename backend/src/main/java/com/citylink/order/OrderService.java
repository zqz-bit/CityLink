package com.citylink.order;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.citylink.common.BusinessException;
import com.citylink.common.IdGenerator;
import com.citylink.mapper.BenefitCampaignMapper;
import com.citylink.mapper.BenefitOrderMapper;
import com.citylink.mapper.PaymentRecordMapper;
import com.citylink.mapper.ProcessedMessageMapper;
import com.citylink.message.EventProducer;
import com.citylink.message.KafkaTopics;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private static final String GROUP_ORDER = "citylink-order";

    private final BenefitOrderMapper orders;
    private final BenefitCampaignMapper campaigns;
    private final PaymentRecordMapper payments;
    private final ProcessedMessageMapper processedMessages;
    private final EventProducer events;
    private final IdGenerator ids;

    public OrderService(
            BenefitOrderMapper orders,
            BenefitCampaignMapper campaigns,
            PaymentRecordMapper payments,
            ProcessedMessageMapper processedMessages,
            EventProducer events,
            IdGenerator ids) {
        this.orders = orders;
        this.campaigns = campaigns;
        this.payments = payments;
        this.processedMessages = processedMessages;
        this.events = events;
        this.ids = ids;
    }

    @Transactional
    public void createOrderFromClaim(Dto.EventEnvelope envelope, String topic, String messageKey) {
        if (alreadyProcessed(envelope.eventId(), GROUP_ORDER)) {
            return;
        }
        Map<String, Object> payload = envelope.payload();
        long userId = asLong(payload.get("userId"));
        long campaignId = asLong(payload.get("campaignId"));
        String intentId = String.valueOf(payload.get("orderIntentId"));
        String idemKey = String.valueOf(payload.get("idempotencyKey"));
        Entity.BenefitCampaign campaign = campaigns.selectById(campaignId);
        if (campaign == null) {
            throw new BusinessException("NOT_FOUND", "campaign not found");
        }

        Entity.BenefitOrder order = new Entity.BenefitOrder();
        LocalDateTime now = LocalDateTime.now();
        order.setId(ids.nextId());
        order.setOrderNo(ids.nextCode("ORDER"));
        order.setOrderIntentId(intentId);
        order.setUserId(userId);
        order.setCampaignId(campaignId);
        order.setVenueId(campaign.getVenueId());
        order.setAmount(campaign.getSalePrice());
        order.setStatus("PENDING_PAYMENT");
        order.setIdempotencyKey(idemKey);
        order.setExpireAt(now.plusMinutes(15));
        order.setVersion(0);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        try {
            orders.insert(order);
            campaigns.update(null, new LambdaUpdateWrapper<Entity.BenefitCampaign>()
                    .eq(Entity.BenefitCampaign::getId, campaignId)
                    .gt(Entity.BenefitCampaign::getStockAvailable, 0)
                    .setSql("stock_available = stock_available - 1")
                    .setSql("version = version + 1")
                    .set(Entity.BenefitCampaign::getUpdatedAt, now));
            events.send(KafkaTopics.ORDER_CREATED, order.getOrderNo(), KafkaTopics.ORDER_CREATED,
                    Map.of("orderNo", order.getOrderNo(), "orderIntentId", intentId, "userId", userId));
        } catch (DuplicateKeyException ignored) {
            // Unique indexes are the final guard for duplicate Kafka deliveries and repeated claims.
        }
        markProcessed(envelope.eventId(), topic, messageKey, GROUP_ORDER);
    }

    public Entity.BenefitOrder byIntent(String intentId, long userId) {
        Entity.BenefitOrder order = orders.selectOne(new LambdaQueryWrapper<Entity.BenefitOrder>()
                .eq(Entity.BenefitOrder::getOrderIntentId, intentId)
                .eq(Entity.BenefitOrder::getUserId, userId));
        if (order == null) {
            throw new BusinessException("NOT_FOUND", "order is not created yet");
        }
        return order;
    }

    public Entity.BenefitOrder byOrderNo(String orderNo, long userId) {
        Entity.BenefitOrder order = orders.selectOne(new LambdaQueryWrapper<Entity.BenefitOrder>()
                .eq(Entity.BenefitOrder::getOrderNo, orderNo)
                .eq(Entity.BenefitOrder::getUserId, userId));
        if (order == null) {
            throw new BusinessException("NOT_FOUND", "order not found");
        }
        return order;
    }

    @Transactional
    public Entity.BenefitOrder mockPay(String orderNo, long userId, String idemKey, Dto.MockPayRequest request) {
        Entity.BenefitOrder order = byOrderNo(orderNo, userId);
        if ("PAID".equals(order.getStatus()) || "USED".equals(order.getStatus())) {
            return order;
        }
        if (!"PENDING_PAYMENT".equals(order.getStatus())) {
            throw new BusinessException("ORDER_STATE_INVALID", "order cannot be paid");
        }
        String paymentNo = request.paymentNo() == null || request.paymentNo().isBlank()
                ? ids.nextCode("PAY")
                : request.paymentNo();
        String callbackId = request.callbackId() == null || request.callbackId().isBlank()
                ? "mock-pay:" + orderNo + ":" + (idemKey == null ? paymentNo : idemKey)
                : request.callbackId();
        paid(order, paymentNo, callbackId);
        return byOrderNo(orderNo, userId);
    }

    @Transactional
    public Entity.BenefitOrder paymentCallback(Dto.PaymentCallbackRequest request) {
        Entity.BenefitOrder order = orders.selectOne(new LambdaQueryWrapper<Entity.BenefitOrder>()
                .eq(Entity.BenefitOrder::getOrderNo, request.orderNo()));
        if (order == null) {
            throw new BusinessException("NOT_FOUND", "order not found");
        }
        paid(order, request.paymentNo(), request.callbackId());
        return orders.selectById(order.getId());
    }

    @Transactional
    public Entity.BenefitOrder use(String orderNo, long userId) {
        Entity.BenefitOrder order = byOrderNo(orderNo, userId);
        if ("USED".equals(order.getStatus())) {
            return order;
        }
        int changed = orders.update(null, new LambdaUpdateWrapper<Entity.BenefitOrder>()
                .eq(Entity.BenefitOrder::getOrderNo, orderNo)
                .eq(Entity.BenefitOrder::getUserId, userId)
                .eq(Entity.BenefitOrder::getStatus, "PAID")
                .set(Entity.BenefitOrder::getStatus, "USED")
                .set(Entity.BenefitOrder::getUsedAt, LocalDateTime.now())
                .setSql("version = version + 1")
                .set(Entity.BenefitOrder::getUpdatedAt, LocalDateTime.now()));
        if (changed == 0) {
            throw new BusinessException("ORDER_STATE_INVALID", "order cannot be used");
        }
        return byOrderNo(orderNo, userId);
    }

    @Transactional
    public int closeExpiredOrders() {
        List<Entity.BenefitOrder> expired = orders.selectList(new LambdaQueryWrapper<Entity.BenefitOrder>()
                .eq(Entity.BenefitOrder::getStatus, "PENDING_PAYMENT")
                .lt(Entity.BenefitOrder::getExpireAt, LocalDateTime.now())
                .last("limit 100"));
        int count = 0;
        for (Entity.BenefitOrder order : expired) {
            count += orders.update(null, new LambdaUpdateWrapper<Entity.BenefitOrder>()
                    .eq(Entity.BenefitOrder::getId, order.getId())
                    .eq(Entity.BenefitOrder::getStatus, "PENDING_PAYMENT")
                    .set(Entity.BenefitOrder::getStatus, "CLOSED")
                    .set(Entity.BenefitOrder::getClosedAt, LocalDateTime.now())
                    .setSql("version = version + 1")
                    .set(Entity.BenefitOrder::getUpdatedAt, LocalDateTime.now()));
        }
        return count;
    }

    private void paid(Entity.BenefitOrder order, String paymentNo, String callbackId) {
        if (paymentNo == null || paymentNo.isBlank()) {
            paymentNo = ids.nextCode("PAY");
        }
        if (callbackId == null || callbackId.isBlank()) {
            callbackId = paymentNo;
        }
        LocalDateTime now = LocalDateTime.now();
        Entity.PaymentRecord record = new Entity.PaymentRecord();
        record.setId(ids.nextId());
        record.setPaymentNo(paymentNo);
        record.setOrderNo(order.getOrderNo());
        record.setUserId(order.getUserId());
        record.setAmount(order.getAmount() == null ? BigDecimal.ZERO : order.getAmount());
        record.setStatus("SUCCESS");
        record.setProvider("mock");
        record.setCallbackId(callbackId);
        record.setPaidAt(now);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        try {
            payments.insert(record);
        } catch (DuplicateKeyException ignored) {
            return;
        }
        int changed = orders.update(null, new LambdaUpdateWrapper<Entity.BenefitOrder>()
                .eq(Entity.BenefitOrder::getOrderNo, order.getOrderNo())
                .eq(Entity.BenefitOrder::getStatus, "PENDING_PAYMENT")
                .set(Entity.BenefitOrder::getStatus, "PAID")
                .set(Entity.BenefitOrder::getPaidAt, now)
                .setSql("version = version + 1")
                .set(Entity.BenefitOrder::getUpdatedAt, now));
        if (changed > 0) {
            events.send(KafkaTopics.ORDER_PAID, order.getOrderNo(), KafkaTopics.ORDER_PAID,
                    Map.of("orderNo", order.getOrderNo(), "userId", order.getUserId()));
        }
    }

    private boolean alreadyProcessed(String eventId, String group) {
        return processedMessages.selectOne(new LambdaQueryWrapper<Entity.ProcessedMessage>()
                .eq(Entity.ProcessedMessage::getEventId, eventId)
                .eq(Entity.ProcessedMessage::getConsumerGroup, group)) != null;
    }

    private void markProcessed(String eventId, String topic, String key, String group) {
        Entity.ProcessedMessage message = new Entity.ProcessedMessage();
        message.setId(ids.nextId());
        message.setEventId(eventId);
        message.setTopicName(topic);
        message.setMessageKey(key);
        message.setConsumerGroup(group);
        message.setProcessedAt(LocalDateTime.now());
        try {
            processedMessages.insert(message);
        } catch (DuplicateKeyException ignored) {
        }
    }

    private long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }
}
