package com.citylink.growth;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class GrowthService {
    private final StringRedisTemplate redis;

    public GrowthService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Map<String, Object> checkin(long userId) {
        LocalDate today = LocalDate.now();
        String key = key(userId, YearMonth.from(today));
        int offset = today.getDayOfMonth() - 1;
        redis.opsForValue().setBit(key, offset, true);
        redis.expire(key, java.time.Duration.ofDays(400));
        return Map.of("checked", true, "continuousDays", continuousDays(userId, today));
    }

    public List<Boolean> month(long userId, String yyyyMM) {
        YearMonth month = YearMonth.parse(yyyyMM, DateTimeFormatter.ofPattern("yyyyMM"));
        String key = key(userId, month);
        List<Boolean> result = new ArrayList<>();
        for (int i = 0; i < month.lengthOfMonth(); i++) {
            Boolean bit = redis.opsForValue().getBit(key, i);
            result.add(Boolean.TRUE.equals(bit));
        }
        return result;
    }

    private int continuousDays(long userId, LocalDate today) {
        int days = 0;
        LocalDate cursor = today;
        while (days < 366) {
            Boolean checked = redis.opsForValue().getBit(key(userId, YearMonth.from(cursor)), cursor.getDayOfMonth() - 1);
            if (!Boolean.TRUE.equals(checked)) {
                break;
            }
            days++;
            cursor = cursor.minusDays(1);
        }
        return days;
    }

    private String key(long userId, YearMonth month) {
        return "sign:" + userId + ":" + month.format(DateTimeFormatter.ofPattern("yyyyMM"));
    }
}
