package com.copymylife.copymylife.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts attempts per key in fixed windows that end on their own: a key that went over its limit
 * is allowed again once its window is over, so nobody is ever locked out for good. Counts live in
 * memory, at most MAX_KEYS of them (finished windows are dropped first, then the oldest), so the
 * limiter cannot grow without bound. A restart forgets the counts, which only ever lets requests
 * through, never blocks them; with more than one instance each one counts its own requests.
 */
@Component
public class RequestRateLimiter {

    static final int MAX_KEYS = 20_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    private record Window(long startedAt, long length, int count) {
        boolean over(long now) {
            return now - startedAt >= length;
        }
    }

    public RequestRateLimiter() {
        this(Clock.systemUTC());
    }

    RequestRateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Counts one attempt for the key. Empty when it is allowed; otherwise the whole seconds until
     * the key's window ends (at least 1), and the attempt is not counted.
     */
    public OptionalLong tryAcquire(String key, int limit, Duration window) {
        long now = clock.millis();
        long[] wait = {0};

        windows.compute(key, (k, current) -> {
            if (current == null || current.over(now)) {
                return new Window(now, window.toMillis(), 1);
            }
            if (current.count() >= limit) {
                wait[0] = current.startedAt() + current.length() - now;
                return current;
            }
            return new Window(current.startedAt(), current.length(), current.count() + 1);
        });

        trim(now);

        return wait[0] > 0 ? OptionalLong.of(Math.max(1, (wait[0] + 999) / 1000)) : OptionalLong.empty();
    }

    // Seconds until the key may try again, without counting an attempt; empty when it may now.
    public OptionalLong blockedFor(String key, int limit) {
        long now = clock.millis();
        Window current = windows.get(key);

        if (current == null || current.over(now) || current.count() < limit) {
            return OptionalLong.empty();
        }

        return OptionalLong.of(Math.max(1, (current.startedAt() + current.length() - now + 999) / 1000));
    }

    public void forget(String key) {
        windows.remove(key);
    }

    int size() {
        return windows.size();
    }

    private void trim(long now) {
        if (windows.size() <= MAX_KEYS) {
            return;
        }

        windows.entrySet().removeIf(entry -> entry.getValue().over(now));

        int excess = windows.size() - MAX_KEYS;
        if (excess > 0) {
            windows.entrySet().stream()
                    .sorted(Comparator.comparingLong(entry -> entry.getValue().startedAt()))
                    .limit(excess)
                    .map(Map.Entry::getKey)
                    .toList()
                    .forEach(windows::remove);
        }
    }
}
