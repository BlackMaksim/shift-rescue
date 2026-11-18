package com.shiftrescue.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

final class PilotSearchLimit {
    static final int MAX_SEARCHES = 10;
    static final Duration WINDOW = Duration.ofSeconds(30);

    private final Clock clock;
    private final Map<String, ArrayDeque<Instant>> requests = new HashMap<>();

    PilotSearchLimit(Clock clock) {
        this.clock = clock;
    }

    synchronized boolean allow(String account) {
        Instant now = clock.instant();
        Instant expired = now.minus(WINDOW);
        requests.values().removeIf(times -> {
            while (!times.isEmpty() && !times.getFirst().isAfter(expired)) {
                times.removeFirst();
            }
            return times.isEmpty();
        });
        var recent = requests.computeIfAbsent(account, key -> new ArrayDeque<>());
        if (recent.size() >= MAX_SEARCHES) {
            return false;
        }
        recent.addLast(now);
        return true;
    }
}
