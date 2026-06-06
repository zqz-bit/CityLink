package com.citylink.campaign;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citylink.common.BusinessException;
import com.citylink.common.IdGenerator;
import com.citylink.common.RedisRateLimiter;
import com.citylink.mapper.BenefitCampaignMapper;
import com.citylink.message.EventProducer;
import com.citylink.message.KafkaTopics;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.citylink.security.CurrentUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CampaignService {
    private final BenefitCampaignMapper campaigns;
    private final StringRedisTemplate redis;
    private final RedissonClient redisson;
    private final DefaultRedisScript<Object> flashClaimScript;
    private final EventProducer events;
    private final RedisRateLimiter limiter;
    private final IdGenerator ids;
    private final ObjectMapper objectMapper;

    public CampaignService(
            BenefitCampaignMapper campaigns,
            StringRedisTemplate redis,
            RedissonClient redisson,
            @Qualifier("flashClaimScript") DefaultRedisScript<Object> flashClaimScript,
            EventProducer events,
            RedisRateLimiter limiter,
            IdGenerator ids,
            ObjectMapper objectMapper) {
        this.campaigns = campaigns;
        this.redis = redis;
        this.redisson = redisson;
        this.flashClaimScript = flashClaimScript;
        this.events = events;
        this.limiter = limiter;
        this.ids = ids;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Entity.BenefitCampaign create(Dto.CampaignCreateRequest request) {
        LocalDateTime now = LocalDateTime.now();
        Entity.BenefitCampaign campaign = new Entity.BenefitCampaign();
        campaign.setId(ids.nextId());
        campaign.setVenueId(request.venueId());
        campaign.setTitle(request.title());
        campaign.setDescription(request.description());
        campaign.setOriginalPrice(request.originalPrice());
        campaign.setSalePrice(request.salePrice());
        campaign.setStockTotal(request.stockTotal());
        campaign.setStockAvailable(request.stockTotal());
        campaign.setUserLimit(request.userLimit() == null ? 1 : request.userLimit());
        campaign.setSaleStartAt(request.saleStartAt());
        campaign.setSaleEndAt(request.saleEndAt());
        campaign.setValidStartAt(request.validStartAt());
        campaign.setValidEndAt(request.validEndAt());
        campaign.setStatus(0);
        campaign.setVersion(0);
        campaign.setCreatedAt(now);
        campaign.setUpdatedAt(now);
        campaigns.insert(campaign);
        return campaign;
    }

    @Transactional
    public Entity.BenefitCampaign publish(long id) {
        Entity.BenefitCampaign campaign = requireCampaign(id);
        RLock lock = redisson.getLock("lock:campaign:publish:" + id);
        try {
            if (!lock.tryLock(2, 10, TimeUnit.SECONDS)) {
                throw new BusinessException("SYSTEM_BUSY", "campaign is being published");
            }
            campaign.setStatus(1);
            campaign.setUpdatedAt(LocalDateTime.now());
            campaign.setVersion(campaign.getVersion() + 1);
            campaigns.updateById(campaign);
            Duration ttl = Duration.between(LocalDateTime.now(), campaign.getSaleEndAt().plusDays(7));
            if (ttl.isNegative() || ttl.isZero()) {
                ttl = Duration.ofDays(1);
            }
            redis.opsForValue().set(stockKey(id), campaign.getStockAvailable().toString(), ttl);
            return campaign;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException("SYSTEM_BUSY", "publish interrupted");
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    public List<Entity.BenefitCampaign> active(String cityCode) {
        LocalDateTime now = LocalDateTime.now();
        return campaigns.selectList(new LambdaQueryWrapper<Entity.BenefitCampaign>()
                .eq(Entity.BenefitCampaign::getStatus, 1)
                .le(Entity.BenefitCampaign::getSaleStartAt, now)
                .ge(Entity.BenefitCampaign::getSaleEndAt, now)
                .orderByDesc(Entity.BenefitCampaign::getCreatedAt)
                .last("limit 50"));
    }

    public Entity.BenefitCampaign detail(long id) {
        return requireCampaign(id);
    }

    public Dto.ClaimResponse claim(long campaignId, String idemKey, CurrentUser user) {
        if (idemKey == null || idemKey.isBlank()) {
            throw new BusinessException("IDEMPOTENCY_REQUIRED", "Idempotency-Key header is required");
        }
        if (!limiter.allow("rate:flash:user:" + user.id(), 1, Duration.ofSeconds(1))) {
            throw new BusinessException("RATE_LIMITED", "too many flash claim requests");
        }
        Entity.BenefitCampaign campaign = requireCampaign(campaignId);
        LocalDateTime now = LocalDateTime.now();
        if (campaign.getStatus() != 1) {
            throw new BusinessException("CAMPAIGN_NOT_STARTED", "campaign is not published");
        }
        if (now.isBefore(campaign.getSaleStartAt())) {
            throw new BusinessException("CAMPAIGN_NOT_STARTED", "campaign has not started");
        }
        if (now.isAfter(campaign.getSaleEndAt())) {
            throw new BusinessException("CAMPAIGN_ENDED", "campaign has ended");
        }

        String orderIntentId = ids.nextCode("INTENT");
        Map<String, Object> payload = Map.of(
                "orderIntentId", orderIntentId,
                "userId", user.id(),
                "campaignId", campaignId,
                "venueId", campaign.getVenueId(),
                "amount", campaign.getSalePrice(),
                "idempotencyKey", idemKey);
        String pendingJson = toJson(Map.of(
                "topic", KafkaTopics.FLASH_CLAIM_ACCEPTED,
                "key", campaignId + ":" + user.id(),
                "eventType", KafkaTopics.FLASH_CLAIM_ACCEPTED,
                "payload", payload));

        Object result = redis.execute(
                flashClaimScript,
                List.of(stockKey(campaignId), buyersKey(campaignId), idemKey(campaignId, user.id(), idemKey),
                        "flash:pending:zset"),
                Long.toString(user.id()),
                Long.toString(campaignId),
                idemKey,
                orderIntentId,
                Long.toString(System.currentTimeMillis()),
                pendingJson,
                "86400");
        if (!(result instanceof List<?> values) || values.isEmpty()) {
            throw new BusinessException("SYSTEM_BUSY", "flash claim script failed");
        }
        int code = Integer.parseInt(values.get(0).toString());
        String value = values.size() > 1 ? values.get(1).toString() : "";
        if (code == 1) {
            return new Dto.ClaimResponse(value, "ACCEPTED", "duplicate request accepted");
        }
        if (code == 2) {
            throw new BusinessException("CAMPAIGN_SOLD_OUT", "campaign is sold out");
        }
        if (code == 3) {
            throw new BusinessException("CAMPAIGN_ALREADY_CLAIMED", "user already claimed this campaign");
        }
        if (code != 0) {
            throw new BusinessException("CAMPAIGN_NOT_STARTED", "campaign status invalid");
        }
        events.send(KafkaTopics.FLASH_CLAIM_ACCEPTED, campaignId + ":" + user.id(),
                        KafkaTopics.FLASH_CLAIM_ACCEPTED, payload)
                .whenComplete((unused, ex) -> {
                    if (ex == null) {
                        redis.opsForZSet().remove("flash:pending:zset", pendingJson);
                    }
                });
        return new Dto.ClaimResponse(value, "ACCEPTED", "request accepted, query order later");
    }

    private Entity.BenefitCampaign requireCampaign(long id) {
        Entity.BenefitCampaign campaign = campaigns.selectById(id);
        if (campaign == null) {
            throw new BusinessException("NOT_FOUND", "campaign not found");
        }
        return campaign;
    }

    private String stockKey(long id) {
        return "flash:stock:" + id;
    }

    private String buyersKey(long id) {
        return "flash:buyers:" + id;
    }

    private String idemKey(long campaignId, long userId, String idemKey) {
        return "flash:idem:" + campaignId + ":" + userId + ":" + idemKey;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalArgumentException(ex);
        }
    }
}
