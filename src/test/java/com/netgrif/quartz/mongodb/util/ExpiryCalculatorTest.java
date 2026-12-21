package com.netgrif.quartz.mongodb.util;

import com.netgrif.quartz.mongodb.Clocks;
import com.netgrif.quartz.mongodb.Constants;
import com.netgrif.quartz.mongodb.cluster.Scheduler;
import com.netgrif.quartz.mongodb.dao.SchedulerDao;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExpiryCalculatorTest {

    private static final String DEFAULT_INSTANCE_ID = "test instance";
    private static final long JOB_TIMEOUT_MILLIS = 100L;
    private static final long TRIGGER_TIMEOUT_MILLIS = 10000L;
    private static final boolean IS_CLUSTERED = true;

    @Test
    @DisplayName("should tell if job lock has exired")
    void shouldTellIfJobLockHasExpired() {
        long timeInPast = -10000L;
        Clock clock = Clocks.constClock(101);
        ExpiryCalculator calc = createCalc(clock);
        Scheduler deadScheduler = createScheduler(timeInPast);
        ExpiryCalculator deadCalc = createCalc(clock, deadScheduler);

        // Expired lock: 101 - 0 > 100 (timeout)
        assertTrue(calc.isJobLockExpired(createDoc(0)));
        assertTrue(deadCalc.isJobLockExpired(createDoc(timeInPast)));

        // Not expired: 101 - 1/101 <= 100
        assertFalse(calc.isJobLockExpired(createDoc(1)));
        assertFalse(calc.isJobLockExpired(createDoc(101)));

        // CheckIn expired
        assertTrue(deadCalc.isJobLockExpired(createDoc(10)));
    }

    @Test
    @DisplayName("should tell if trigger lock has expired")
    void shouldTellIfTriggerLockHasExpired() {
        Clock clock = Clocks.constClock(10001L);

        // Tests for alive scheduler
        Scheduler aliveScheduler = createScheduler(5000); // lastCheckinTime = 5000
        ExpiryCalculator calc = createCalc(clock, aliveScheduler);

        // Expired lock: 10001 - 0 > 10000 (timeout)
        assertTrue(calc.isTriggerLockExpired(createDoc(0)));

        // Not expired: 10001 - 1/10001 <= 10000
        assertFalse(calc.isTriggerLockExpired(createDoc(1)));
        assertFalse(calc.isTriggerLockExpired(createDoc(10001)));

        // Tests for dead scheduler
        Scheduler deadScheduler = createScheduler(0); // lastCheckinTime = 0
        ExpiryCalculator deadCalc = createCalc(clock, deadScheduler);

        // Expired lock: 10001 - 0 > 10000 (timeout)
        assertTrue(deadCalc.isTriggerLockExpired(createDoc(0)));

        // Dead scheduler: lock is expired regardless of lock time
        assertTrue(deadCalc.isTriggerLockExpired(createDoc(1)));
        assertTrue(deadCalc.isTriggerLockExpired(createDoc(10001)));
    }

    private static Scheduler createScheduler() {
        return createScheduler(100L);
    }

    private static Scheduler createScheduler(long lastCheckinTime) {
        return new Scheduler("sname", DEFAULT_INSTANCE_ID, lastCheckinTime, 100L);
    }

    private static SchedulerDao createSchedulerDao(Scheduler scheduler) {
        SchedulerDao dao = mock(SchedulerDao.class);
        when(dao.findInstance(anyString())).thenReturn(scheduler);
        when(dao.isNotSelf(scheduler)).thenReturn(true);
        return dao;
    }

    private static ExpiryCalculator createCalc(Clock clock) {
        return createCalc(clock, createScheduler());
    }

    private static ExpiryCalculator createCalc(Clock clock, Scheduler scheduler) {
        return new ExpiryCalculator(createSchedulerDao(scheduler), clock,
                JOB_TIMEOUT_MILLIS, TRIGGER_TIMEOUT_MILLIS, IS_CLUSTERED);
    }

    private static Document createDoc(long lockTime) {
        return new Document(Constants.LOCK_TIME, new Date(lockTime))
                .append(Constants.LOCK_INSTANCE_ID, DEFAULT_INSTANCE_ID);
    }
}
