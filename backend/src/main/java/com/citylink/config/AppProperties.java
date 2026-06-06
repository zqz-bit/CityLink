package com.citylink.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "citylink")
public record AppProperties(Jwt jwt, Admin admin, Ai ai) {
    public record Jwt(String issuer, String secret, long accessTokenMinutes, long refreshTokenDays) {
    }

    public record Admin(String phone) {
    }

    public record Ai(String baseUrl, String apiKey, String model, long timeoutSeconds, int dailyQuota) {
    }
}
