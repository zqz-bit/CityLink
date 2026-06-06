package com.citylink.common;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class IdGenerator {
    private static final long EPOCH = 1_704_067_200_000L;
    private final AtomicInteger sequence = new AtomicInteger();

    public long nextId() {
        long millis = System.currentTimeMillis() - EPOCH;
        int seq = sequence.getAndIncrement() & 0x3ff;
        return (millis << 10) | seq;
    }

    public String nextCode(String prefix) {
        String date = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                .withZone(ZoneOffset.UTC)
                .format(Instant.now());
        return prefix + "_" + date + "_" + Long.toUnsignedString(nextId(), 36).toUpperCase();
    }
}
