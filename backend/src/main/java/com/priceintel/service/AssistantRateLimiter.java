package com.priceintel.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class AssistantRateLimiter {
    private static final int MAX_REQUESTS = 12;
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void check(String key) {
        Instant now = Instant.now();
        windows.entrySet().removeIf(entry -> entry.getValue().resetAt().isBefore(now));
        Window window = windows.compute(key, (ignored, current) -> current == null || current.resetAt().isBefore(now)
                ? new Window(new AtomicInteger(1), now.plus(WINDOW))
                : new Window(new AtomicInteger(current.count().incrementAndGet()), current.resetAt()));
        if (window.count().get() > MAX_REQUESTS) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "AI request limit reached. Please wait a few minutes before trying again.");
        }
    }

    private record Window(AtomicInteger count, Instant resetAt) {}
}
