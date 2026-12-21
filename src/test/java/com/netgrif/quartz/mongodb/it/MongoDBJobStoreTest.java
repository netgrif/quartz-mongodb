package com.netgrif.quartz.mongodb.it;

import com.mongodb.client.model.Updates;
import com.netgrif.quartz.mongodb.JobDataConverter;
import com.netgrif.quartz.mongodb.MongoDBJobStore;
import com.netgrif.quartz.mongodb.MongoHelper;
import com.netgrif.quartz.mongodb.trigger.TriggerConverter;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.CalendarIntervalScheduleBuilder;
import org.quartz.CronScheduleBuilder;
import org.quartz.DailyTimeIntervalScheduleBuilder;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.TimeOfDay;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.quartz.impl.matchers.GroupMatcher;
import org.quartz.simpl.SimpleClassLoadHelper;
import org.quartz.spi.OperableTrigger;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.netgrif.quartz.mongodb.QuartzHelper.in2Months;
import static com.netgrif.quartz.mongodb.QuartzHelper.inSeconds;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.quartz.DateBuilder.IntervalUnit.HOUR;
import static org.quartz.Trigger.TriggerState.ERROR;
import static org.quartz.Trigger.TriggerState.NORMAL;
import static org.quartz.Trigger.TriggerState.PAUSED;

class MongoDBJobStoreTest {

    private MongoDBJobStore store;

    @BeforeAll
    static void setupSpec() {
        MongoHelper.dropTestDB();
    }

    @BeforeEach
    void setup() throws Exception {
        store = makeStore();
        MongoHelper.purgeCollections();
    }

    @AfterEach
    void cleanup() {
        store.shutdown();
    }

    @Test
    @DisplayName("should store a job")
    void shouldStoreAJob() throws Exception {
        JobDetail job = makeJob("test-storing-jobs");
        JobKey key = new JobKey("test-storing-jobs", "tests");

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);

        assertEquals(1, MongoHelper.getCount("jobs"));
        assertEquals(1, store.getNumberOfJobs());
        assertEquals(Set.of(key), store.getJobKeys(GroupMatcher.groupEquals("tests")));
        assertTrue(store.getJobKeys(GroupMatcher.groupEquals("sabbra-cadabra")).isEmpty());
        assertEquals(Set.of(key), store.getJobKeys(GroupMatcher.groupStartsWith("te")));
        assertEquals(Set.of(key), store.getJobKeys(GroupMatcher.groupEndsWith("sts")));
        assertEquals(Set.of(key), store.getJobKeys(GroupMatcher.groupContains("es")));
    }

    @Test
    @DisplayName("should store trigger with simple schedule")
    void shouldStoreTriggerWithSimpleSchedule() throws Exception {
        String desc = "just a trigger";
        JobDetail job = makeJob("test-storing-triggers1");
        TriggerKey tk = new TriggerKey("test-storing-triggers1", "tests");
        OperableTrigger tr = (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity(tk)
                .withDescription(desc)
                .forJob(job)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule().withRepeatCount(10).withIntervalInMilliseconds(400))
                .build();
        TriggerKey key = new TriggerKey("test-storing-triggers1", "tests");

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr, false);

        assertEquals(NORMAL, store.getTriggerState(tk));
        assertEquals(1, MongoHelper.getCount("jobs"));
        assertEquals(1, MongoHelper.getCount("triggers"));
        assertEquals(1, store.getNumberOfTriggers());
        Document m = firstTrigger("test-storing-triggers1");
        assertEquals("waiting", m.get("state"));
        assertEquals(desc, m.get("description"));
        assertNumber(400, m.get("repeatInterval"));
        assertNumber(0, m.get("timesTriggered"));
        assertTrue(m.containsKey("startTime"));
        assertTrue(m.containsKey("finalFireTime"));
        assertKeyWithNull(m, "nextFireTime");
        assertKeyWithNull(m, "endTime");
        assertKeyWithNull(m, "previousFireTime");
        assertTrue(hasJob(m.get("jobId")));
        assertEquals(Set.of(key), store.getTriggerKeys(GroupMatcher.groupEquals("tests")));
        assertTrue(store.getTriggerKeys(GroupMatcher.groupEquals("sabbra-cadabra")).isEmpty());
        assertEquals(Set.of(key), store.getTriggerKeys(GroupMatcher.groupStartsWith("te")));
        assertEquals(Set.of(key), store.getTriggerKeys(GroupMatcher.groupEndsWith("sts")));
        assertEquals(Set.of(key), store.getTriggerKeys(GroupMatcher.groupContains("es")));
    }

    @Test
    @DisplayName("should store trigger with cron schedule")
    void shouldStoreTriggerWithCronSchedule() throws Exception {
        String desc = "just a trigger that uses a cron expression schedule";
        JobDetail job = makeJob("test-storing-triggers2");
        String cronExp = "0 0 15 L-1 * ?";
        OperableTrigger tr = (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity("test-storing-triggers2", "tests")
                .withDescription(desc)
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(CronScheduleBuilder.cronSchedule(cronExp))
                .build();

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr, false);

        assertEquals(1, MongoHelper.getCount("jobs"));
        assertEquals(1, MongoHelper.getCount("triggers"));
        assertEquals(1, store.getNumberOfTriggers());
        Document m = firstTrigger("test-storing-triggers2");
        assertEquals(desc, m.get("description"));
        assertEquals(cronExp, m.get("cronExpression"));
        assertTrue(m.containsKey("startTime"));
        assertTrue(m.containsKey("timezone"));
        assertKeyWithNull(m, "nextFireTime");
        assertKeyWithNull(m, "previousFireTime");
        assertTrue(hasJob(m.get("jobId")));
    }

    @Test
    @DisplayName("should store triggers with daily interval schedule")
    void shouldStoreTriggersWithDailyIntervalSchedule() throws Exception {
        String desc = "just a trigger that uses a daily interval schedule";
        JobDetail job = makeJob("test-storing-triggers3");
        OperableTrigger tr = (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity("test-storing-triggers3", "tests")
                .withDescription(desc)
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(DailyTimeIntervalScheduleBuilder.dailyTimeIntervalSchedule()
                        .onEveryDay()
                        .startingDailyAt(TimeOfDay.hourMinuteAndSecondOfDay(9, 0, 0))
                        .endingDailyAt(TimeOfDay.hourMinuteAndSecondOfDay(18, 0, 0))
                        .withIntervalInHours(2))
                .build();

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr, false);

        assertEquals(1, MongoHelper.getCount("jobs"));
        assertEquals(1, MongoHelper.getCount("triggers"));
        assertEquals(1, store.getNumberOfTriggers());
        Document m = firstTrigger("test-storing-triggers3");
        Document endTimeOfDay = m.get("endTimeOfDay", Document.class);
        assertNumber(18, endTimeOfDay.get("hour"));
        assertNumber(0, endTimeOfDay.get("minute"));
        assertNumber(0, endTimeOfDay.get("second"));
        Document startTimeOfDay = m.get("startTimeOfDay", Document.class);
        assertNumber(9, startTimeOfDay.get("hour"));
        assertNumber(0, startTimeOfDay.get("minute"));
        assertNumber(0, startTimeOfDay.get("second"));
        assertEquals(desc, m.get("description"));
        assertNumber(2, m.get("repeatInterval"));
        assertEquals(HOUR.name(), m.get("repeatIntervalUnit"));
        assertTrue(m.containsKey("startTime"));
        assertTrue(m.containsKey("endTime"));
        assertKeyWithNull(m, "nextFireTime");
        assertKeyWithNull(m, "previousFireTime");
        assertTrue(hasJob(m.get("jobId")));
    }

    @Test
    @DisplayName("should store trigger with calendar interval schedule")
    void shouldStoreTriggerWithCalendarIntervalSchedule() throws Exception {
        String desc = "just a trigger that uses a daily interval schedule";
        JobDetail job = makeJob("test-storing-triggers4");
        OperableTrigger tr = (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity("test-storing-triggers4", "tests")
                .withDescription(desc)
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(CalendarIntervalScheduleBuilder.calendarIntervalSchedule()
                        .withIntervalInHours(4))
                .build();

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr, false);

        assertEquals(1, MongoHelper.getCount("jobs"));
        assertEquals(1, MongoHelper.getCount("triggers"));
        assertEquals(1, store.getNumberOfTriggers());
        Document m = firstTrigger("test-storing-triggers4");
        assertEquals(desc, m.get("description"));
        assertNumber(4, m.get("repeatInterval"));
        assertEquals(HOUR.name(), m.get("repeatIntervalUnit"));
        assertTrue(m.containsKey("startTime"));
        assertTrue(m.containsKey("endTime"));
        assertKeyWithNull(m, "nextFireTime");
        assertKeyWithNull(m, "previousFireTime");
        assertTrue(hasJob(m.get("jobId")));
    }

    @Test
    @DisplayName("should pause trigger")
    void shouldPauseTrigger() throws Exception {
        JobDetail job = makeJob("test-pause-trigger");
        TriggerKey tk = new TriggerKey("test-pause-trigger", "tests");
        OperableTrigger tr = calendarIntervalTrigger(tk, job);

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr, false);
        store.pauseTrigger(tk);

        assertNotNull(firstTrigger("test-pause-trigger"));
        assertEquals(PAUSED, store.getTriggerState(tk));

        store.resumeTrigger(tk);

        assertNotNull(firstTrigger("test-pause-trigger"));
        assertEquals(NORMAL, store.getTriggerState(tk));
    }

    @Test
    @DisplayName("should pause triggers")
    void shouldPauseTriggers() throws Exception {
        JobDetail job = makeJob("job-in-test-pause-triggers", "main-tests");
        TriggerKey tk1 = new TriggerKey("test-pause-triggers1", "main-tests");
        OperableTrigger tr1 = calendarIntervalTrigger(tk1, job);
        TriggerKey tk2 = new TriggerKey("test-pause-triggers2", "alt-tests");
        OperableTrigger tr2 = simpleTrigger(tk2, job);

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr1, false);
        store.storeTrigger(tr2, false);

        assertEquals(2, MongoHelper.getCount("triggers"));
        assertEquals(2, store.getNumberOfTriggers());

        store.pauseTriggers(GroupMatcher.groupStartsWith("main"));

        assertEquals("paused", firstTrigger("test-pause-triggers1", "main-tests").get("state"));
        assertEquals(PAUSED, store.getTriggerState(tk1));

        assertEquals("waiting", firstTrigger("test-pause-triggers2", "alt-tests").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk2));
        assertEquals(Set.of("main-tests"), store.getPausedTriggerGroups());

        store.resumeTriggers(GroupMatcher.groupStartsWith("main"));

        assertEquals("waiting", firstTrigger("test-pause-triggers1", "main-tests").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk1));
        assertTrue(store.getPausedTriggerGroups().isEmpty());
    }

    @Test
    @DisplayName("should return job group names")
    void shouldReturnJobGroupNames() throws Exception {
        JobDetail job1 = makeJob("job-in-test-job-group-names", "test-job1");
        JobDetail job2 = makeJob("job-in-test-job-group-names", "test-job2");

        store.storeJob(job1, false);
        store.storeJob(job2, false);

        assertEquals(List.of("test-job1", "test-job2"), store.getJobGroupNames());
    }

    @Test
    @DisplayName("should return trigger group names")
    void shouldReturnTriggerGroupNames() throws Exception {
        JobDetail job1 = makeJob("job-in-test-trigger-group-names", "test-job1");
        OperableTrigger tr1 = describedCalendarIntervalTrigger(
                new TriggerKey("trigger-in-test-trigger-group-names", "test-trigger-1"), job1);
        JobDetail job2 = makeJob("job-in-test-trigger-group-names", "test-job2");
        OperableTrigger tr2 = describedCalendarIntervalTrigger(
                new TriggerKey("trigger-in-test-trigger-group-names", "test-trigger-2"), job2);

        store.storeJob(job1, false);
        store.storeTrigger(tr1, false);
        store.storeJob(job2, false);
        store.storeTrigger(tr2, false);

        assertEquals(List.of("test-trigger-1", "test-trigger-2"), store.getTriggerGroupNames());
    }

    @Test
    @DisplayName("should pause all triggers")
    void shouldPauseAllTriggers() throws Exception {
        JobDetail job = makeJob("job-in-test-pause-all-triggers", "main-tests");
        TriggerKey tk1 = new TriggerKey("test-pause-all-triggers1", "main-tests");
        OperableTrigger tr1 = calendarIntervalTrigger(tk1, job);
        TriggerKey tk2 = new TriggerKey("test-pause-all-triggers2", "alt-tests");
        OperableTrigger tr2 = simpleTrigger(tk2, job);

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr1, false);
        store.storeTrigger(tr2, false);
        store.pauseAll();

        assertEquals("paused", firstTrigger("test-pause-all-triggers1", "main-tests").get("state"));
        assertEquals(PAUSED, store.getTriggerState(tk1));
        assertEquals("paused", firstTrigger("test-pause-all-triggers2", "alt-tests").get("state"));
        assertEquals(PAUSED, store.getTriggerState(tk2));
        assertEquals(Set.of("main-tests", "alt-tests"), store.getPausedTriggerGroups());

        store.resumeAll();

        assertEquals("waiting", firstTrigger("test-pause-all-triggers1", "main-tests").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk1));
        assertEquals("waiting", firstTrigger("test-pause-all-triggers2", "alt-tests").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk2));
        assertTrue(store.getPausedTriggerGroups().isEmpty());
    }

    @Test
    @DisplayName("should pause job")
    void shouldPauseJob() throws Exception {
        JobKey jk = new JobKey("test-pause-job", "tests");
        JobDetail job = makeJob("test-pause-job");
        TriggerKey tk = new TriggerKey("test-pause-job", "tests");
        OperableTrigger tr = calendarIntervalTrigger(tk, job);

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr, false);
        store.pauseJob(jk);

        assertEquals("paused", firstTrigger("test-pause-job").get("state"));
        assertEquals(PAUSED, store.getTriggerState(tk));

        store.resumeTrigger(tk);

        assertEquals("waiting", firstTrigger("test-pause-job").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk));
    }

    @Test
    @DisplayName("should pause jobs")
    void shouldPauseJobs() throws Exception {
        JobDetail j1 = makeJob("job-in-test-pause-jobs1", "main-tests");
        TriggerKey tk1 = new TriggerKey("test-pause-jobs1", "main-tests");
        OperableTrigger tr1 = calendarIntervalTrigger(tk1, j1);
        JobDetail j2 = makeJob("job-in-test-pause-jobs2", "alt-tests");
        TriggerKey tk2 = new TriggerKey("test-pause-jobs2", "alt-tests");
        OperableTrigger tr2 = simpleTrigger(tk2, j2);

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJobAndTrigger(j1, tr1);
        store.storeJobAndTrigger(j2, tr2);

        assertEquals(2, MongoHelper.getCount("jobs"));
        assertEquals(2, MongoHelper.getCount("triggers"));
        assertEquals(2, store.getNumberOfJobs());
        assertEquals(2, store.getNumberOfTriggers());

        store.pauseJobs(GroupMatcher.groupStartsWith("main"));

        assertEquals("paused", firstTrigger("test-pause-jobs1", "main-tests").get("state"));
        assertEquals(PAUSED, store.getTriggerState(tk1));
        assertEquals("waiting", firstTrigger("test-pause-jobs2", "alt-tests").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk2));
        assertTrue(store.getPausedTriggerGroups().isEmpty());
        assertEquals(Set.of("main-tests"), store.getPausedJobGroups());

        store.resumeJobs(GroupMatcher.groupStartsWith("main"));

        assertEquals("waiting", firstTrigger("test-pause-jobs1", "main-tests").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk1));
        assertTrue(store.getPausedTriggerGroups().isEmpty());
    }

    @Test
    @DisplayName("should reset trigger from error state")
    void shouldResetTriggerFromErrorState() throws Exception {
        String desc = "just a trigger that uses a daily interval schedule";
        JobDetail job = makeJob("test-storing-triggers-reset");
        TriggerKey tk = new TriggerKey("test-storing-triggers-reset", "reset-tests");
        OperableTrigger tr = (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity(tk)
                .withDescription(desc)
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(CalendarIntervalScheduleBuilder.calendarIntervalSchedule()
                        .withIntervalInHours(4))
                .build();

        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("triggers"));

        store.storeJob(job, false);
        store.storeTrigger(tr, false);
        store.getTriggerCollection().updateMany(new Document(), Updates.set("state", "error"));

        assertEquals("error", firstTrigger("test-storing-triggers-reset", "reset-tests").get("state"));
        store.resetTriggerFromErrorState(tk);

        assertEquals("waiting", firstTrigger("test-storing-triggers-reset", "reset-tests").get("state"));
        assertEquals(NORMAL, store.getTriggerState(tk));
        assertTrue(store.getPausedTriggerGroups().isEmpty());
    }

    @Test
    @DisplayName("should acquire next trigger")
    void shouldAcquireNextTrigger() throws Exception {
        // Tests whether can acquire next trigger in case of trigger lock.
        // It creates 3 triggers and tries to acquire them one-by-one, which results
        // in locking triggers one-by-one in subsequent calls. At the end all should
        // be locked and should not acquire more.
        JobDetail j1 = makeJob("job-in-test-acquire-next-trigger-job1", "main-tests");
        TriggerKey tk1 = new TriggerKey("test-acquire-next-trigger-trigger1", "main-tests");
        OperableTrigger tr1 = repeatingTriggerStartingIn(2, tk1, j1);
        JobDetail j2 = makeJob("job-in-test-acquire-next-trigger-job2", "main-tests");
        TriggerKey tk2 = new TriggerKey("test-acquire-next-trigger-trigger2", "main-tests");
        OperableTrigger tr2 = repeatingTriggerStartingIn(5, tk2, j2);
        JobDetail j3 = makeJob("job-in-test-acquire-next-trigger-job3", "main-tests");
        TriggerKey tk3 = new TriggerKey("test-acquire-next-trigger-trigger3", "main-tests");
        OperableTrigger tr3 = repeatingTriggerStartingIn(10, tk3, j3);

        tr1.computeFirstFireTime(null);
        tr2.computeFirstFireTime(null);
        tr3.computeFirstFireTime(null);
        store.storeJob(j1, false);
        store.storeTrigger(tr1, false);
        store.storeJob(j2, false);
        store.storeTrigger(tr2, false);
        store.storeJob(j3, false);
        store.storeTrigger(tr3, false);

        assertTrue(store.acquireNextTriggers(10, 1, 0).isEmpty());

        long ff = tr1.getNextFireTime().getTime();

        assertEquals(tk1, store.acquireNextTriggers(ff + 10000, 1, 0).get(0).getKey());
        assertEquals(tk2, store.acquireNextTriggers(ff + 10000, 1, 0).get(0).getKey());
        assertEquals(tk3, store.acquireNextTriggers(ff + 10000, 1, 0).get(0).getKey());
        assertTrue(store.acquireNextTriggers(ff + 10000, 1, 0).isEmpty());
    }

    @Test
    @DisplayName("should acquire new triggers and update state for those without existing job")
    void shouldAcquireNewTriggersAndUpdateStateForThoseWithoutExistingJob() throws Exception {
        JobDetail j1 = makeJob("job-in-test-acquire-next-trigger-job1", "main-tests");
        TriggerKey tk1 = new TriggerKey("test-acquire-next-trigger-trigger1", "main-tests");
        OperableTrigger tr1 = (OperableTrigger) TriggerBuilder.newTrigger()
                .startAt(inSeconds(2))
                .withIdentity(tk1)
                .forJob(j1)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule())
                .build();
        TriggerKey triggerWithoutJobKey = new TriggerKey("triggerWithoutJob", "main-tests");
        OperableTrigger triggerWithoutJob = (OperableTrigger) TriggerBuilder.newTrigger()
                .startAt(inSeconds(5))
                .withIdentity(triggerWithoutJobKey)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule())
                .build();
        JobDetail j2 = makeJob("job-in-test-acquire-next-trigger-job2", "main-tests");
        TriggerKey tk2 = new TriggerKey("test-acquire-next-trigger-trigger2", "main-tests");
        OperableTrigger tr2 = (OperableTrigger) TriggerBuilder.newTrigger()
                .startAt(inSeconds(7))
                .withIdentity(tk2)
                .forJob(j2)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule())
                .build();

        tr1.computeFirstFireTime(null);
        triggerWithoutJob.computeFirstFireTime(null);
        tr2.computeFirstFireTime(null);

        // jobs with triggers are stored
        store.storeJobAndTrigger(j1, tr1);
        store.storeJobAndTrigger(j2, tr2);
        // omits checks for job existing when storing triggers (references a non-existing job id):
        store.getTriggerCollection().insertOne(
                new TriggerConverter(null, new JobDataConverter(true)).toDocument(triggerWithoutJob, ObjectId.get()));
        long ff = tr1.getNextFireTime().getTime();

        List<OperableTrigger> acquiredTriggers = store.acquireNextTriggers(ff + 10000, 2, 0);

        assertEquals(2, acquiredTriggers.size());
        assertEquals(tr1, acquiredTriggers.get(0));
        assertEquals(tr2, acquiredTriggers.get(1));
        assertEquals(ERROR, store.getTriggerState(triggerWithoutJob.getKey()));
    }

    private static Document firstTrigger(String name) {
        return firstTrigger(name, "tests");
    }

    private static Document firstTrigger(String name, String group) {
        return MongoHelper.getFirst("triggers", Map.<String, Object>of("keyName", name, "keyGroup", group));
    }

    private static boolean hasJob(Object jobId) {
        return MongoHelper.getFirst("jobs", Map.<String, Object>of("_id", jobId)) != null;
    }

    private static void assertNumber(long expected, Object actual) {
        assertNotNull(actual);
        assertEquals(expected, ((Number) actual).longValue());
    }

    private static void assertKeyWithNull(Document doc, String key) {
        assertTrue(doc.containsKey(key), "missing key " + key);
        assertNull(doc.get(key), "expected null in " + key);
    }

    private static JobDetail makeJob(String name) {
        return makeJob(name, "tests");
    }

    private static JobDetail makeJob(String name, String group) {
        return JobBuilder.newJob(NoOpJob.class).withIdentity(name, group).build();
    }

    private static OperableTrigger calendarIntervalTrigger(TriggerKey key, JobDetail job) {
        return (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity(key)
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(CalendarIntervalScheduleBuilder.calendarIntervalSchedule()
                        .withIntervalInHours(4))
                .build();
    }

    private static OperableTrigger describedCalendarIntervalTrigger(TriggerKey key, JobDetail job) {
        return (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity(key)
                .withDescription("description")
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(CalendarIntervalScheduleBuilder.calendarIntervalSchedule()
                        .withIntervalInHours(4))
                .build();
    }

    private static OperableTrigger simpleTrigger(TriggerKey key, JobDetail job) {
        return (OperableTrigger) TriggerBuilder.newTrigger()
                .startNow()
                .withIdentity(key)
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withRepeatCount(10)
                        .withIntervalInMilliseconds(400))
                .build();
    }

    private static OperableTrigger repeatingTriggerStartingIn(int seconds, TriggerKey key, JobDetail job) {
        return (OperableTrigger) TriggerBuilder.newTrigger()
                .startAt(inSeconds(seconds))
                .withIdentity(key)
                .endAt(in2Months())
                .forJob(job)
                .withSchedule(SimpleScheduleBuilder.simpleSchedule()
                        .withRepeatCount(2)
                        .withIntervalInSeconds(400))
                .build();
    }

    private static MongoDBJobStore makeStore() throws Exception {
        MongoDBJobStore store = new MongoDBJobStore();
        store.setInstanceName("quartz_mongodb_test");
        store.setDbName(MongoHelper.testDatabaseName);
        store.setAddresses("127.0.0.1:" + MongoHelper.DEFAULT_MONGO_PORT);
        store.initialize(new SimpleClassLoadHelper(), null);
        return store;
    }

    public static class NoOpJob implements Job {
        @Override
        public void execute(JobExecutionContext context) {
        }
    }
}
