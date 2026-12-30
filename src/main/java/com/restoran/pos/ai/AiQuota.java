package com.restoran.pos.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Kullanıcı başına kayan pencereli dakikalık kota (bellekte). Her kayıt yalnızca ConcurrentHashMap.compute
 * içinde değiştirilir; bir dakikadır kullanılmayan kayıtlar dakikada bir temizlenir.
 */
@Component
public class AiQuota {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final Clock clock;
    private final int requestsPerMinute;
    private final Map<String, Deque<Instant>> requests = new ConcurrentHashMap<>();
    private final AtomicLong nextCleanupMillis = new AtomicLong();

    public AiQuota(Clock clock, @Value("${pos.ai.requests-per-minute}") int requestsPerMinute) {
        this.clock = clock;
        this.requestsPerMinute = requestsPerMinute;
    }

    public void consume(String userKey) {
        Instant now = clock.instant();
        cleanup(now);
        long[] retryAfter = {0};
        requests.compute(userKey, (key, existing) -> {
            Deque<Instant> times = existing == null ? new ArrayDeque<>() : existing;
            prune(times, now);
            if (times.size() < requestsPerMinute) {
                times.addLast(now);
            } else {
                Instant oldest = times.isEmpty() ? now : times.peekFirst();
                long millis = Duration.between(now, oldest.plus(WINDOW)).toMillis();
                retryAfter[0] = Math.max(1, (millis + 999) / 1000);
            }
            return times;
        });
        if (retryAfter[0] > 0) {
            throw new AiQuotaExceededException(retryAfter[0]);
        }
    }

    int trackedUsers() {
        return requests.size();
    }

    private void cleanup(Instant now) {
        long due = nextCleanupMillis.get();
        if (now.toEpochMilli() < due || !nextCleanupMillis.compareAndSet(due, now.plus(WINDOW).toEpochMilli())) {
            return;
        }
        requests.keySet().forEach(user -> requests.computeIfPresent(user, (key, times) -> {
            prune(times, now);
            return times.isEmpty() ? null : times;
        }));
    }

    private static void prune(Deque<Instant> times, Instant now) {
        Instant limit = now.minus(WINDOW);
        while (!times.isEmpty() && !times.peekFirst().isAfter(limit)) {
            times.removeFirst();
        }
    }
}
