package com.citylink.venue;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.citylink.common.BusinessException;
import com.citylink.common.IdGenerator;
import com.citylink.mapper.VenueDetailMapper;
import com.citylink.mapper.VenueSpaceMapper;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executor;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VenueService {
    private static final TypeReference<List<String>> LIST_OF_STRING = new TypeReference<>() {
    };

    private final VenueSpaceMapper venues;
    private final VenueDetailMapper details;
    private final StringRedisTemplate redis;
    private final RedissonClient redisson;
    private final ObjectMapper objectMapper;
    private final IdGenerator ids;
    private final Executor cacheRebuildExecutor;
    private final Random random = new Random();
    private final Cache<Long, Dto.VenueView> localCache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofMinutes(5))
            .build();

    public VenueService(
            VenueSpaceMapper venues,
            VenueDetailMapper details,
            StringRedisTemplate redis,
            RedissonClient redisson,
            ObjectMapper objectMapper,
            IdGenerator ids,
            Executor cacheRebuildExecutor) {
        this.venues = venues;
        this.details = details;
        this.redis = redis;
        this.redisson = redisson;
        this.objectMapper = objectMapper;
        this.ids = ids;
        this.cacheRebuildExecutor = cacheRebuildExecutor;
    }

    @PostConstruct
    void loadVenueBloom() {
        try {
            RBloomFilter<Long> bloom = redisson.getBloomFilter("bf:venue:id");
            bloom.tryInit(1_000_000, 0.01);
            venues.selectList(new LambdaQueryWrapper<Entity.VenueSpace>().select(Entity.VenueSpace::getId))
                    .forEach(v -> bloom.add(v.getId()));
        } catch (Exception ignored) {
            // Redis may not be ready during a cold container start; normal queries still use DB fallback.
        }
    }

    public Dto.VenueView getVenue(long id) {
        Dto.VenueView local = localCache.getIfPresent(id);
        if (local != null && local.logicalExpireAt().isAfter(LocalDateTime.now())) {
            trackVenueView(id, local.cityCode());
            return local;
        }
        Dto.VenueView fromRedis = readRedisVenue(id);
        if (fromRedis != null) {
            localCache.put(id, fromRedis);
            if (fromRedis.logicalExpireAt().isBefore(LocalDateTime.now())) {
                rebuildAsync(id);
            }
            trackVenueView(id, fromRedis.cityCode());
            return fromRedis;
        }
        if (looksImpossible(id)) {
            throw new BusinessException("NOT_FOUND", "venue not found");
        }
        Dto.VenueView fromDb = loadFromDb(id);
        if (fromDb == null) {
            redis.opsForValue().set("cache:null:venue:" + id, "1", Duration.ofMinutes(2));
            throw new BusinessException("NOT_FOUND", "venue not found");
        }
        writeRedisVenue(fromDb);
        localCache.put(id, fromDb);
        trackVenueView(id, fromDb.cityCode());
        return fromDb;
    }

    @Transactional
    public Dto.VenueView createVenue(Dto.VenueCreateRequest request, long ownerId) {
        LocalDateTime now = LocalDateTime.now();
        Entity.VenueSpace venue = new Entity.VenueSpace();
        venue.setId(ids.nextId());
        venue.setOwnerUserId(ownerId);
        venue.setCategoryId(request.categoryId());
        venue.setName(request.name());
        venue.setCityCode(request.cityCode());
        venue.setAddress(request.address());
        venue.setLongitude(request.longitude());
        venue.setLatitude(request.latitude());
        venue.setAvgScore(BigDecimal.ZERO);
        venue.setScoreCount(0);
        venue.setPriceLevel(request.priceLevel() == null ? 1 : request.priceLevel());
        venue.setCoverUrl(request.coverUrl());
        venue.setStatus(1);
        venue.setVersion(0);
        venue.setCreatedAt(now);
        venue.setUpdatedAt(now);
        venues.insert(venue);

        Entity.VenueDetail detail = new Entity.VenueDetail();
        detail.setVenueId(venue.getId());
        detail.setOpeningHours(request.openingHours());
        detail.setPhone(request.phone());
        detail.setDescription(request.description());
        detail.setTags(toJson(request.tags() == null ? List.of() : request.tags()));
        detail.setFacilities(toJson(request.facilities() == null ? List.of() : request.facilities()));
        detail.setCreatedAt(now);
        detail.setUpdatedAt(now);
        details.insert(detail);

        Dto.VenueView view = toView(venue, detail);
        writeRedisVenue(view);
        addGeo(view);
        try {
            redisson.<Long>getBloomFilter("bf:venue:id").add(venue.getId());
        } catch (Exception ignored) {
        }
        return view;
    }

    public List<Dto.VenueView> nearby(String cityCode, long categoryId, BigDecimal lng, BigDecimal lat, double radius,
            int page, int pageSize) {
        String key = geoKey(cityCode, categoryId);
        List<Long> ids = new ArrayList<>();
        try {
            var args = RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                    .includeDistance()
                    .sortAscending()
                    .limit(Math.max(1, page) * Math.max(1, pageSize));
            GeoResults<RedisGeoCommands.GeoLocation<String>> results = redis.opsForGeo().radius(
                    key,
                    new Circle(new Point(lng.doubleValue(), lat.doubleValue()),
                            new Distance(radius / 1000.0d, Metrics.KILOMETERS)),
                    args);
            if (results != null) {
                for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : results) {
                    ids.add(Long.parseLong(result.getContent().getName()));
                }
            }
        } catch (Exception ignored) {
        }
        int from = Math.max(0, (Math.max(1, page) - 1) * Math.max(1, pageSize));
        int to = Math.min(ids.size(), from + Math.max(1, pageSize));
        if (ids.size() > from) {
            return ids.subList(from, to).stream().map(this::getVenue).toList();
        }
        return venues.selectList(new LambdaQueryWrapper<Entity.VenueSpace>()
                        .eq(Entity.VenueSpace::getCityCode, cityCode)
                        .eq(Entity.VenueSpace::getCategoryId, categoryId)
                        .eq(Entity.VenueSpace::getStatus, 1)
                        .last("limit " + Math.max(1, pageSize)))
                .stream().map(v -> getVenue(v.getId())).toList();
    }

    public List<Dto.VenueView> search(String keyword, String cityCode, int page, int pageSize) {
        return venues.selectList(new LambdaQueryWrapper<Entity.VenueSpace>()
                        .eq(cityCode != null && !cityCode.isBlank(), Entity.VenueSpace::getCityCode, cityCode)
                        .like(keyword != null && !keyword.isBlank(), Entity.VenueSpace::getName, keyword)
                        .eq(Entity.VenueSpace::getStatus, 1)
                        .last("limit " + Math.max(1, pageSize) + " offset "
                                + Math.max(0, (Math.max(1, page) - 1) * Math.max(1, pageSize))))
                .stream().map(v -> getVenue(v.getId())).toList();
    }

    public void refreshCache(long venueId) {
        Dto.VenueView view = loadFromDb(venueId);
        if (view == null) {
            redis.delete("cache:venue:" + venueId);
            localCache.invalidate(venueId);
            return;
        }
        writeRedisVenue(view);
        localCache.put(venueId, view);
        addGeo(view);
    }

    public long uv(long venueId, LocalDate date) {
        String key = "uv:venue:" + venueId + ":" + DateTimeFormatter.BASIC_ISO_DATE.format(date);
        Long size = redis.opsForHyperLogLog().size(key);
        return size == null ? 0 : size;
    }

    public List<String> hotVenueIds(String cityCode) {
        String key = "rank:venue:hot:" + cityCode + ":" + DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now());
        var range = redis.opsForZSet().reverseRange(key, 0, 9);
        return range == null ? List.of() : range.stream().toList();
    }

    private Dto.VenueView readRedisVenue(long id) {
        if (Boolean.TRUE.equals(redis.hasKey("cache:null:venue:" + id))) {
            throw new BusinessException("NOT_FOUND", "venue not found");
        }
        String json = redis.opsForValue().get("cache:venue:" + id);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Dto.VenueView.class);
        } catch (Exception ex) {
            return null;
        }
    }

    private Dto.VenueView loadFromDb(long id) {
        Entity.VenueSpace venue = venues.selectById(id);
        if (venue == null || venue.getStatus() == 0) {
            return null;
        }
        return toView(venue, details.selectById(id));
    }

    private Dto.VenueView toView(Entity.VenueSpace venue, Entity.VenueDetail detail) {
        return new Dto.VenueView(
                venue.getId(),
                venue.getCategoryId(),
                venue.getName(),
                venue.getCityCode(),
                venue.getAddress(),
                venue.getLongitude(),
                venue.getLatitude(),
                venue.getAvgScore(),
                venue.getPriceLevel(),
                venue.getCoverUrl(),
                detail == null ? null : detail.getOpeningHours(),
                detail == null ? null : detail.getPhone(),
                detail == null ? null : detail.getDescription(),
                parseList(detail == null ? null : detail.getTags()),
                parseList(detail == null ? null : detail.getFacilities()),
                LocalDateTime.now().plusMinutes(10));
    }

    private void writeRedisVenue(Dto.VenueView view) {
        redis.opsForValue().set("cache:venue:" + view.id(), toJson(view),
                Duration.ofMinutes(30 + random.nextInt(10)));
    }

    private void rebuildAsync(long id) {
        RLock lock = redisson.getLock("lock:venue:rebuild:" + id);
        if (lock.tryLock()) {
            cacheRebuildExecutor.execute(() -> {
                try {
                    Dto.VenueView fresh = loadFromDb(id);
                    if (fresh != null) {
                        writeRedisVenue(fresh);
                        localCache.put(id, fresh);
                    }
                } finally {
                    if (lock.isHeldByCurrentThread()) {
                        lock.unlock();
                    }
                }
            });
        }
    }

    private boolean looksImpossible(long id) {
        try {
            Boolean mightExist = redisson.<Long>getBloomFilter("bf:venue:id").contains(id);
            return Boolean.FALSE.equals(mightExist);
        } catch (Exception ex) {
            return false;
        }
    }

    private void addGeo(Dto.VenueView venue) {
        redis.opsForGeo().add(geoKey(venue.cityCode(), venue.categoryId()),
                new Point(venue.longitude().doubleValue(), venue.latitude().doubleValue()),
                venue.id().toString());
    }

    private void trackVenueView(long venueId, String cityCode) {
        String visitor = "visitor:" + Thread.currentThread().threadId();
        String date = DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.now());
        redis.opsForHyperLogLog().add("uv:venue:" + venueId + ":" + date, visitor);
        redis.opsForZSet().incrementScore("rank:venue:hot:" + cityCode + ":" + date, Long.toString(venueId), 1.0);
    }

    private String geoKey(String cityCode, long categoryId) {
        return "geo:venue:" + cityCode + ":" + categoryId;
    }

    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, LIST_OF_STRING);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalArgumentException(ex);
        }
    }
}
