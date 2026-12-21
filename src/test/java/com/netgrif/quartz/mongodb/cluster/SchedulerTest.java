package com.netgrif.quartz.mongodb.cluster;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchedulerTest {

    private static Scheduler createScheduler(long lastCheckinTime, long checkinInterval) {
        return new Scheduler("name", "id", lastCheckinTime, checkinInterval);
    }

    @Test
    @DisplayName("should tell when scheduler is alive")
    void shouldTellWhenSchedulerIsAlive() {
        // Checkin time was within expected time frame
        assertFalse(createScheduler(0, 0).isDefunct(0));
        assertFalse(createScheduler(0, 0).isDefunct(Scheduler.TIME_EPSILON));
        assertFalse(createScheduler(1, 0).isDefunct(Scheduler.TIME_EPSILON + 1));
        assertFalse(createScheduler(0, 1).isDefunct(Scheduler.TIME_EPSILON + 1));
        assertFalse(createScheduler(1, 1).isDefunct(Scheduler.TIME_EPSILON + 2));
    }

    @Test
    @DisplayName("should tell when scheduler is defunct")
    void shouldTellWhenSchedulerIsDefunct() {
        // 1 tick after expected checkin time
        assertTrue(createScheduler(0, 0).isDefunct(Scheduler.TIME_EPSILON + 1));
        assertTrue(createScheduler(1, 0).isDefunct(Scheduler.TIME_EPSILON + 2));
        assertTrue(createScheduler(0, 1).isDefunct(Scheduler.TIME_EPSILON + 2));
        assertTrue(createScheduler(1, 1).isDefunct(Scheduler.TIME_EPSILON + 3));
    }
}
