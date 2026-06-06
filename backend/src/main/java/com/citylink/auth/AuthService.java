package com.citylink.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.citylink.common.BusinessException;
import com.citylink.common.Hashing;
import com.citylink.common.IdGenerator;
import com.citylink.common.RedisRateLimiter;
import com.citylink.config.AppProperties;
import com.citylink.mapper.MemberAccountMapper;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.citylink.security.JwtService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Random;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final MemberAccountMapper accounts;
    private final StringRedisTemplate redis;
    private final RedisRateLimiter limiter;
    private final JwtService jwtService;
    private final AppProperties properties;
    private final IdGenerator ids;
    private final Random random = new Random();

    public AuthService(
            MemberAccountMapper accounts,
            StringRedisTemplate redis,
            RedisRateLimiter limiter,
            JwtService jwtService,
            AppProperties properties,
            IdGenerator ids) {
        this.accounts = accounts;
        this.redis = redis;
        this.limiter = limiter;
        this.jwtService = jwtService;
        this.properties = properties;
        this.ids = ids;
    }

    public Map<String, Object> sendOtp(String phone) {
        String phoneHash = phoneHash(phone);
        if (!limiter.allow("rate:otp:" + phoneHash, 1, Duration.ofMinutes(1))) {
            throw new BusinessException("RATE_LIMITED", "otp can be sent once per minute");
        }
        String code = "%06d".formatted(random.nextInt(1_000_000));
        redis.opsForValue().set("otp:login:" + phoneHash, code, Duration.ofMinutes(5));
        return Map.of("phoneHash", phoneHash, "devCode", code, "ttlSeconds", 300);
    }

    @Transactional
    public Dto.LoginResponse login(String phone, String code) {
        String phoneHash = phoneHash(phone);
        String saved = redis.opsForValue().get("otp:login:" + phoneHash);
        if (saved == null || !saved.equals(code)) {
            throw new BusinessException("AUTH_INVALID_OTP", "invalid otp code");
        }
        Entity.MemberAccount account = accounts.selectOne(
                new LambdaQueryWrapper<Entity.MemberAccount>().eq(Entity.MemberAccount::getPhoneHash, phoneHash));
        LocalDateTime now = LocalDateTime.now();
        if (account == null) {
            account = new Entity.MemberAccount();
            account.setId(ids.nextId());
            account.setPhoneHash(phoneHash);
            account.setNickname("CityUser" + Long.toUnsignedString(account.getId(), 36).toUpperCase());
            account.setCityCode("SHA");
            account.setRoleCode(phone.equals(properties.admin().phone()) ? "ADMIN" : "USER");
            account.setStatus(1);
            account.setCreatedAt(now);
            account.setUpdatedAt(now);
            accounts.insert(account);
        } else {
            account.setUpdatedAt(now);
            accounts.updateById(account);
        }
        redis.delete("otp:login:" + phoneHash);
        String access = jwtService.accessToken(account.getId(), account.getRoleCode());
        String refresh = jwtService.refreshToken(account.getId(), account.getRoleCode());
        return new Dto.LoginResponse(access, refresh,
                new Dto.LoginUser(account.getId(), account.getNickname(), account.getRoleCode()));
    }

    private String phoneHash(String phone) {
        if (phone == null || !phone.matches("^1\\d{10}$")) {
            throw new BusinessException("VALIDATION_FAILED", "phone must be a mainland China mobile number");
        }
        return Hashing.sha256("citylink:" + phone);
    }
}
