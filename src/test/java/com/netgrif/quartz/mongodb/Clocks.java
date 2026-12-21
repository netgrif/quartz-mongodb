package com.netgrif.quartz.mongodb;

import com.netgrif.quartz.mongodb.util.Clock;

import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test clocks with deterministic time.
 */
public final class Clocks {

    private Clocks() {
    }

    public static Clock constClock() {
        return constClock(0);
    }

    public static Clock constClock(final long millis) {
        return new Clock() {
            @Override
            public long millis() {
                return millis;
            }

            @Override
            public Date now() {
                return new Date(millis);
            }
        };
    }

    public static Clock incClock() {
        return incClock(new AtomicInteger(0));
    }

    public static Clock incClock(final AtomicInteger counter) {
        return new Clock() {
            @Override
            public long millis() {
                return counter.incrementAndGet();
            }

            @Override
            public Date now() {
                return new Date(counter.incrementAndGet());
            }
        };
    }
}
