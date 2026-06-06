package com.citylink.common;

import java.time.Instant;

public record ApiResponse<T>(String code, String message, T data, String traceId, long timestamp) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("OK", "success", data, TraceIds.current(), Instant.now().toEpochMilli());
    }

    public static <T> ApiResponse<T> error(String code, String message) {
        return new ApiResponse<>(code, message, null, TraceIds.current(), Instant.now().toEpochMilli());
    }
}
