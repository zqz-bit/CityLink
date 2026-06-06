package com.citylink.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

public final class Entity {
    private Entity() {
    }

    @Data
    @TableName("member_account")
    public static class MemberAccount {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String phoneHash;
        private String nickname;
        private String avatarUrl;
        private String cityCode;
        private String roleCode;
        private Integer status;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("member_profile")
    public static class MemberProfile {
        @TableId(type = IdType.INPUT)
        private Long userId;
        private Integer gender;
        private LocalDate birthday;
        private String interestTags;
        private String bio;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("venue_category")
    public static class VenueCategory {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String name;
        private String iconUrl;
        private Integer sortOrder;
        private Integer status;
    }

    @Data
    @TableName("venue_space")
    public static class VenueSpace {
        @TableId(type = IdType.INPUT)
        private Long id;
        private Long ownerUserId;
        private Long categoryId;
        private String name;
        private String cityCode;
        private String address;
        private BigDecimal longitude;
        private BigDecimal latitude;
        private BigDecimal avgScore;
        private Integer scoreCount;
        private Integer priceLevel;
        private String coverUrl;
        private Integer status;
        private Integer version;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("venue_detail")
    public static class VenueDetail {
        @TableId(type = IdType.INPUT)
        private Long venueId;
        private String openingHours;
        private String phone;
        private String description;
        private String tags;
        private String facilities;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("benefit_campaign")
    public static class BenefitCampaign {
        @TableId(type = IdType.INPUT)
        private Long id;
        private Long venueId;
        private String title;
        private String description;
        private BigDecimal originalPrice;
        private BigDecimal salePrice;
        private Integer stockTotal;
        private Integer stockAvailable;
        private Integer userLimit;
        private LocalDateTime saleStartAt;
        private LocalDateTime saleEndAt;
        private LocalDateTime validStartAt;
        private LocalDateTime validEndAt;
        private Integer status;
        private Integer version;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("benefit_order")
    public static class BenefitOrder {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String orderNo;
        private String orderIntentId;
        private Long userId;
        private Long campaignId;
        private Long venueId;
        private BigDecimal amount;
        private String status;
        private String idempotencyKey;
        private LocalDateTime expireAt;
        private LocalDateTime paidAt;
        private LocalDateTime usedAt;
        private LocalDateTime closedAt;
        private Integer version;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("payment_record")
    public static class PaymentRecord {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String paymentNo;
        private String orderNo;
        private Long userId;
        private BigDecimal amount;
        private String status;
        private String provider;
        private String callbackId;
        private LocalDateTime paidAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("experience_story")
    public static class ExperienceStory {
        @TableId(type = IdType.INPUT)
        private Long id;
        private Long authorId;
        private Long venueId;
        private String title;
        private String content;
        private String images;
        private String status;
        private Integer likeCount;
        private Integer commentCount;
        private Integer viewCount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("story_comment")
    public static class StoryComment {
        @TableId(type = IdType.INPUT)
        private Long id;
        private Long storyId;
        private Long userId;
        private Long parentId;
        private String content;
        private String status;
        private LocalDateTime createdAt;
    }

    @Data
    @TableName("story_like_record")
    public static class StoryLikeRecord {
        @TableId(type = IdType.INPUT)
        private Long id;
        private Long storyId;
        private Long userId;
        private LocalDateTime createdAt;
    }

    @Data
    @TableName("follow_connection")
    public static class FollowConnection {
        @TableId(type = IdType.INPUT)
        private Long id;
        private Long followerId;
        private Long targetId;
        private String targetType;
        private LocalDateTime createdAt;
    }

    @Data
    @TableName("idempotent_request")
    public static class IdempotentRequest {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String idemKey;
        private Long userId;
        private String method;
        private String path;
        private String requestHash;
        private String status;
        private String responseBody;
        private LocalDateTime expireAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("processed_message")
    public static class ProcessedMessage {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String eventId;
        private String topicName;
        private String messageKey;
        private String consumerGroup;
        private LocalDateTime processedAt;
    }

    @Data
    @TableName("outbox_event")
    public static class OutboxEvent {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String eventId;
        private String aggregateType;
        private String aggregateId;
        private String topicName;
        private String messageKey;
        private String payload;
        private String status;
        private Integer retryCount;
        private LocalDateTime nextRetryAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("ai_task")
    public static class AiTask {
        @TableId(type = IdType.INPUT)
        private Long id;
        private String taskNo;
        private Long userId;
        private String taskType;
        private String inputHash;
        private String inputJson;
        private String resultJson;
        private String status;
        private String errorMessage;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @TableName("ai_usage_record")
    public static class AiUsageRecord {
        @TableId(type = IdType.INPUT)
        private Long id;
        private Long userId;
        private String taskType;
        private Integer promptTokens;
        private Integer completionTokens;
        private BigDecimal costAmount;
        private LocalDateTime createdAt;
    }
}
