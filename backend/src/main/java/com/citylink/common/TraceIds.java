package com.citylink.common;

import java.util.Optional;
import java.util.UUID;
import org.slf4j.MDC;

public final class TraceIds {
    public static final String HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    private TraceIds() {
    }

    public static String current() {
        return Optional.ofNullable(MDC.get(MDC_KEY)).orElse("NO_TRACE");
    }

    public static String newTraceId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
