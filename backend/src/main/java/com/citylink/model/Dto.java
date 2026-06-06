package com.citylink.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class Dto {
    private Dto() {
    }

    public record OtpSendRequest(String phone) {
    }

    public record OtpLoginRequest(String phone, String code) {
    }

    public record LoginUser(long id, String nickname, String role) {
    }

    public record LoginResponse(String accessToken, String refreshToken, LoginUser user) {
    }

    public record VenueCreateRequest(
            Long categoryId,
            String name,
            String cityCode,
            String address,
            BigDecimal longitude,
            BigDecimal latitude,
            Integer priceLevel,
            String coverUrl,
            String openingHours,
            String phone,
            String description,
            List<String> tags,
            List<String> facilities) {
    }

    public record VenueView(
            Long id,
            Long categoryId,
            String name,
            String cityCode,
            String address,
            BigDecimal longitude,
            BigDecimal latitude,
            BigDecimal avgScore,
            Integer priceLevel,
            String coverUrl,
            String openingHours,
            String phone,
            String description,
            List<String> tags,
            List<String> facilities,
            LocalDateTime logicalExpireAt) {
    }

    public record CampaignCreateRequest(
            Long venueId,
            String title,
            String description,
            BigDecimal originalPrice,
            BigDecimal salePrice,
            Integer stockTotal,
            Integer userLimit,
            LocalDateTime saleStartAt,
            LocalDateTime saleEndAt,
            LocalDateTime validStartAt,
            LocalDateTime validEndAt) {
    }

    public record ClaimResponse(String orderIntentId, String status, String message) {
    }

    public record MockPayRequest(String paymentNo, String callbackId) {
    }

    public record PaymentCallbackRequest(String orderNo, String paymentNo, String callbackId, BigDecimal amount) {
    }

    public record StoryCreateRequest(Long venueId, String title, String content, List<String> images) {
    }

    public record CommentCreateRequest(Long parentId, String content) {
    }

    public record FollowRequest(Long targetId, String targetType) {
    }

    public record FeedItem(Long storyId, Long authorId, String title, String content, LocalDateTime createdAt) {
    }

    public record TripPlanRequest(
            String cityCode,
            BigDecimal lng,
            BigDecimal lat,
            BigDecimal budget,
            Integer durationHours,
            List<String> preferences) {
    }

    public record CampaignCopyRequest(Long venueId, String campaignType, List<String> sellingPoints) {
    }

    public record AiResult(String taskNo, String status, Object result) {
    }

    public record PageResult<T>(List<T> items, int page, int pageSize) {
    }

    public record EventEnvelope(
            String eventId,
            String eventType,
            int schemaVersion,
            String occurredAt,
            String traceId,
            String producer,
            Map<String, Object> payload) {
    }
}
