package com.citylink.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;

@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class ApplicationConfig {
    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Bean
    public Executor cacheRebuildExecutor() {
        return Executors.newFixedThreadPool(4);
    }

    @Bean
    public DefaultRedisScript<Object> flashClaimScript() {
        DefaultRedisScript<Object> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("lua/flash_claim.lua"));
        script.setResultType(Object.class);
        return script;
    }

    @Bean
    public Duration citylinkDefaultTimeout() {
        return Duration.ofSeconds(3);
    }
}
