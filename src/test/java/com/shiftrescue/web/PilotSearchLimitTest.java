package com.shiftrescue.web;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PilotSearchLimitTest {
    @Test
    void enforcesEachAccountsBudgetAndRecoversWhenTheWindowExpires() {
        var clock = new MutableClock();
        var limit = new PilotSearchLimit(clock);
        for (int i = 0; i < PilotSearchLimit.MAX_SEARCHES; i++) {
            assertThat(limit.allow("alice")).isTrue();
        }
        assertThat(limit.allow("alice")).isFalse();
        assertThat(limit.allow("bob")).isTrue();
        clock.now = clock.now.plus(PilotSearchLimit.WINDOW);
        assertThat(limit.allow("alice")).isTrue();
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.EPOCH;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
