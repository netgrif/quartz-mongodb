package com.netgrif.quartz.mongodb.it;

import com.netgrif.quartz.mongodb.MongoHelper;
import com.netgrif.quartz.mongodb.QuartzHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.CalendarIntervalScheduleBuilder;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.ObjectAlreadyExistsException;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.quartz.impl.matchers.GroupMatcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.netgrif.quartz.mongodb.QuartzHelper.inSeconds;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.quartz.impl.matchers.GroupMatcher.groupEquals;

/**
 * These are integration tests from Quartzite.
 * They do a decent job of exercising most of the underlying store operations
 * so we just reuse it here.
 */
class QuartzWithMongoDbStoreTest {

    /**
     * Upper bound for waiting on latches, so a broken scheduler fails the test instead of hanging the build.
     */
    private static final long LATCH_TIMEOUT_SECS = 30;

    private static Scheduler scheduler;

    @BeforeAll
    static void setupSpec() throws SchedulerException {
        MongoHelper.dropTestDB();
        scheduler = QuartzHelper.startDefaultScheduler();
    }

    @AfterAll
    static void cleanupSpec() throws SchedulerException {
        scheduler.shutdown();
    }

    @BeforeEach
    void setup() {
        MongoHelper.purgeCollections();
    }

    @Test
    @DisplayName("scheduler should be started")
    void schedulerShouldBeStarted() throws SchedulerException {
        assertTrue(scheduler.isStarted());
    }

    // Case 1:
    static final CountDownLatch latch1 = new CountDownLatch(10);

    public static class JobA implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            latch1.countDown();
        }
    }

    @Test
    @DisplayName("test basic periodic execution with a job")
    void testBasicPeriodicExecutionWithAJob() throws Exception {
        JobDetail job = JobBuilder.newJob(JobA.class)
                .withIdentity(JobA.class.getName(), "tests")
                .build();
        Trigger trigger = TriggerBuilder.newTrigger()
                .startNow()
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withRepeatCount(10)
                        .withIntervalInMilliseconds(200))
                .build();

        scheduler.scheduleJob(job, trigger);
        JobDetail j = scheduler.getJobDetail(new JobKey(JobA.class.getName(), "tests"));

        assertNotNull(j.getKey());
        assertNull(j.getDescription());
        assertNotNull(j.getJobDataMap());
        assertTrue(latch1.await(LATCH_TIMEOUT_SECS, TimeUnit.SECONDS));
    }

    // Case 2:
    static final AtomicInteger counter2 = new AtomicInteger(0);

    public static class JobB implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            counter2.incrementAndGet();
        }
    }

    @Test
    @DisplayName("test unscheduling of a job")
    void testUnschedulingOfAJob() throws Exception {
        JobKey jk = new JobKey(JobB.class.getName(), "tests");
        TriggerKey tk = new TriggerKey("clojurewerkz.quartzite.test.execution.trigger2", "tests");
        JobDetail job = JobBuilder.newJob(JobB.class)
                .withIdentity(JobB.class.getName(), "tests")
                .build();
        Trigger trigger = TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity("clojurewerkz.quartzite.test.execution.trigger2", "tests")
                .withDescription("just a trigger")
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withRepeatCount(10)
                        .withIntervalInMilliseconds(400))
                .build();

        assertFalse(scheduler.checkExists(jk));
        assertFalse(scheduler.checkExists(tk));

        scheduler.scheduleJob(job, trigger);

        assertTrue(scheduler.checkExists(jk));
        assertTrue(scheduler.checkExists(tk));
        assertNotNull(scheduler.getTrigger(tk));
        assertNotNull(scheduler.getJobDetail(jk));

        Trigger t = scheduler.getTrigger(tk);

        assertNotNull(t.getKey());
        assertNotNull(t.getDescription());
        assertNotNull(t.getStartTime());
        assertNotNull(t.getNextFireTime());
        assertNotNull(scheduler.getJobDetail(jk));
        assertNull(scheduler.getJobDetail(new JobKey("ab88fsyd7f", "k28s8d77s")));
        assertNull(scheduler.getTrigger(new TriggerKey("ab88fsyd7f")));
        assertFalse(scheduler.getTriggerKeys(groupEquals("tests")).isEmpty());
        assertFalse(matchingTriggers(groupEquals("tests")).isEmpty());
        assertFalse(scheduler.getJobKeys(groupEquals("tests")).isEmpty());
        assertFalse(matchingJobs(groupEquals("tests")).isEmpty());

        Thread.sleep(2000);

        assertTrue(scheduler.unscheduleJob(tk));
        assertFalse(scheduler.checkExists(jk));
        assertFalse(scheduler.checkExists(tk));

        Thread.sleep(2000);

        assertTrue(counter2.get() < 7, "executions after unscheduling: " + counter2.get());
    }

    // Case 3:
    static final AtomicInteger counter3 = new AtomicInteger(0);

    public static class JobC implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            counter3.incrementAndGet();
        }
    }

    @Test
    @DisplayName("test manual triggering of a job")
    void testManualTriggeringOfAJob() throws Exception {
        JobKey jk = new JobKey(JobC.class.getName(), "tests");
        JobDetail job = JobBuilder.newJob(JobC.class).withIdentity(jk).build();
        Trigger trigger = TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity("clojurewerkz.quartzite.test.execution.trigger3", "tests")
                .withDescription("just a trigger")
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withRepeatCount(10)
                        .withIntervalInSeconds(2))
                .build();

        scheduler.scheduleJob(job, trigger);
        scheduler.triggerJob(jk);
        Thread.sleep(500);

        assertEquals(2, counter3.get());
    }

    // Case 4:
    static final Map<String, Object> counter4 = Collections.synchronizedMap(new HashMap<>());

    public static class JobD implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            counter4.putAll(ctx.getMergedJobDataMap());
        }
    }

    @Test
    @DisplayName("test job data access")
    void testJobDataAccess() throws Exception {
        JobKey jk = new JobKey(JobD.class.getName(), "tests");
        JobDetail job = JobBuilder.newJob(JobD.class)
                .withIdentity(jk)
                .usingJobData("jobKey", "jobValue")
                .build();
        Trigger trigger = TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity("clojurewerkz.quartzite.test.execution.trigger4", "tests")
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withRepeatCount(10)
                        .withIntervalInSeconds(2))
                .build();

        scheduler.scheduleJob(job, trigger);
        scheduler.triggerJob(jk);
        Thread.sleep(1000);

        assertEquals(Map.of("jobKey", "jobValue"), counter4);
    }

    // Case 5:
    static final AtomicInteger counter5 = new AtomicInteger(0);

    public static class JobE implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            counter5.addAndGet(ctx.getMergedJobDataMap().getInt("jobKey"));
        }
    }

    @Test
    @DisplayName("test job pausing resuming and unscheduling")
    void testJobPausingResumingAndUnscheduling() throws Exception {
        JobKey jk = new JobKey(JobE.class.getName(), "jobs.unscheduling");
        TriggerKey tk = new TriggerKey("test.execution.trigger5", "triggers.unscheduling");
        JobDetail job = JobBuilder.newJob(JobE.class)
                .withIdentity(jk)
                .usingJobData("jobKey", 2)
                .build();
        Trigger trigger = TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity(tk)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withRepeatCount(10)
                        .withIntervalInSeconds(1))
                .build();

        scheduler.scheduleJob(job, trigger);
        scheduler.pauseJob(jk);
        scheduler.resumeJob(jk);
        scheduler.pauseJobs(groupEquals("jobs.unscheduling"));
        scheduler.resumeJobs(groupEquals("jobs.unscheduling"));
        scheduler.pauseTrigger(tk);
        scheduler.resumeTrigger(tk);
        scheduler.pauseTriggers(groupEquals("triggers.unscheduling"));
        scheduler.resumeTriggers(groupEquals("triggers.unscheduling"));
        scheduler.pauseAll();
        scheduler.resumeAll();
        scheduler.unscheduleJob(tk);
        Thread.sleep(300);

        scheduler.unscheduleJobs(List.of(tk));
        scheduler.deleteJob(jk);
        scheduler.deleteJobs(List.of(jk));
        Thread.sleep(3000);
        // With start-now policy some executions
        // manages to get through. In part this test is supposed
        // to demonstrate it as much as test unscheduling/pausing functions. MK.

        assertTrue(counter5.get() < 10, "counter5: " + counter5.get());
    }

    // Case 6:
    static final CountDownLatch latch6 = new CountDownLatch(3);

    public static class JobF implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            latch6.countDown();
        }
    }

    @Test
    @DisplayName("test basic periodic execution with calendar interval schedule")
    void testBasicPeriodicExecutionWithCalendarIntervalSchedule() throws Exception {
        JobDetail job = JobBuilder.newJob(JobF.class).withIdentity(JobF.class.getName(), "tests").build();
        Trigger trigger = TriggerBuilder.newTrigger()
                .startNow()
                .withSchedule(CalendarIntervalScheduleBuilder.calendarIntervalSchedule()
                        .withIntervalInSeconds(2))
                .build();

        scheduler.scheduleJob(job, trigger);

        assertTrue(latch6.await(LATCH_TIMEOUT_SECS, TimeUnit.SECONDS));
    }

    // Case 7:
    static final AtomicInteger counter7 = new AtomicInteger(0);

    public static class JobG implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            counter7.incrementAndGet();
        }
    }

    @Test
    @DisplayName("test double scheduling")
    void testDoubleScheduling() throws Exception {
        JobDetail job = JobBuilder.newJob(JobG.class).withIdentity(JobG.class.getName(), "tests").build();
        Trigger trigger = TriggerBuilder.newTrigger()
                .startAt(inSeconds(2))
                .withSchedule(CalendarIntervalScheduleBuilder.calendarIntervalSchedule()
                        .withIntervalInSeconds(2))
                .build();

        Date date = scheduler.scheduleJob(job, trigger);

        assertNotNull(date);

        // schedule will raise an exception
        assertThrows(ObjectAlreadyExistsException.class, () -> scheduler.scheduleJob(job, trigger));

        // but maybe-schedule will not
        assertFalse(maybeSchedule(job, trigger));
        assertFalse(maybeSchedule(job, trigger));
        assertFalse(maybeSchedule(job, trigger));

        Thread.sleep(7000);

        assertEquals(3, counter7.get());
    }

    @Test
    @DisplayName("schedule via scheduleJobs method")
    void scheduleViaScheduleJobsMethod() throws Exception {
        JobKey jobKey = new JobKey("foo", "bar");
        JobDetail job = JobBuilder.newJob(JobH.class).withIdentity(jobKey).build();
        Trigger trigger = TriggerBuilder.newTrigger().build();
        Map<JobDetail, Set<? extends Trigger>> jobsAndTriggers = new HashMap<>();
        jobsAndTriggers.put(job, Set.of(trigger));

        scheduler.scheduleJobs(jobsAndTriggers, false);

        assertNotNull(scheduler.getJobDetail(jobKey));
        assertEquals(List.of(trigger), scheduler.getTriggersOfJob(jobKey));
    }

    public static class JobH implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
        }
    }

    private static List<JobDetail> matchingJobs(GroupMatcher<JobKey> matcher) throws SchedulerException {
        List<JobDetail> jobs = new ArrayList<>();
        for (JobKey key : scheduler.getJobKeys(matcher)) {
            jobs.add(scheduler.getJobDetail(key));
        }
        return jobs;
    }

    private static List<Trigger> matchingTriggers(GroupMatcher<TriggerKey> matcher) throws SchedulerException {
        List<Trigger> triggers = new ArrayList<>();
        for (TriggerKey key : scheduler.getTriggerKeys(matcher)) {
            triggers.add(scheduler.getTrigger(key));
        }
        return triggers;
    }

    private static boolean maybeSchedule(JobDetail job, Trigger trigger) throws SchedulerException {
        if (scheduler.checkExists(job.getKey()) || scheduler.checkExists(trigger.getKey())) {
            return false;
        }
        return scheduler.scheduleJob(job, trigger) != null;
    }
}
