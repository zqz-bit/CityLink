package com.citylink.ai;

import com.citylink.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class AiClient {
    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient client;

    public AiClient(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(properties.ai().timeoutSeconds()))
                .build();
    }

    @CircuitBreaker(name = "aiClient", fallbackMethod = "fallback")
    public String generate(String taskType, String prompt) {
        if (properties.ai().apiKey() == null || properties.ai().apiKey().isBlank()) {
            return fallback(taskType, prompt, new IllegalStateException("AI_API_KEY is not configured"));
        }
        try {
            Map<String, Object> body = Map.of(
                    "model", properties.ai().model(),
                    "messages", List.of(
                            Map.of("role", "system", "content", "You are CityLink's concise local-life assistant."),
                            Map.of("role", "user", "content", prompt)),
                    "temperature", 0.7);
            String json = objectMapper.writeValueAsString(body);
            String baseUrl = properties.ai().baseUrl().endsWith("/")
                    ? properties.ai().baseUrl().substring(0, properties.ai().baseUrl().length() - 1)
                    : properties.ai().baseUrl();
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(properties.ai().timeoutSeconds()))
                    .header("Authorization", "Bearer " + properties.ai().apiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 300) {
                throw new IllegalStateException("AI API returned " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            return root.at("/choices/0/message/content").asText();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @SuppressWarnings("unused")
    public String fallback(String taskType, String prompt, Throwable ex) {
        return switch (taskType) {
            case "TRIP_PLAN" -> "AI fallback: suggest one nearby highlight, one quiet venue, and one budget-friendly stop.";
            case "CAMPAIGN_COPY" -> "AI fallback: limited-time city experience, clear benefits, nearby convenience, and easy redemption.";
            case "STORY_SUMMARY" -> "AI fallback: concise summary is unavailable; please review the original story content.";
            default -> "AI fallback result because upstream AI is unavailable.";
        };
    }
}
