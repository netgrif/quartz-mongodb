package com.netgrif.quartz.mongodb.it;

import com.netgrif.quartz.mongodb.MongoDBJobStore;
import com.netgrif.quartz.mongodb.MongoHelper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.quartz.*;
import org.quartz.impl.matchers.GroupMatcher;
import org.quartz.simpl.SimpleClassLoadHelper;
import org.quartz.spi.OperableTrigger;

import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests (require MongoDB on localhost, see {@link MongoHelper#DEFAULT_MONGO_PORT}) for group-based queries added in Quartz 2.5
 * and for the related fixes in group matching and bulk removal.
 */
class MongoDBJobStoreGroupQueryTest {

    private MongoDBJobStore store;

    @BeforeEach
    void setUp() throws SchedulerConfigException {
        MongoHelper.purgeCollections();
        store = new MongoDBJobStore();
        store.setInstanceName("quartz_mongodb_test");
        store.setDbName(MongoHelper.testDatabaseName);
        store.setAddresses("127.0.0.1:" + MongoHelper.DEFAULT_MONGO_PORT);
        store.initialize(new SimpleClassLoadHelper(), null);
    }

    @AfterEach
    void tearDown() {
        store.shutdown();
    }

    @Test
    void getJobDetailsShouldReturnJobsInMatchingGroups() throws JobPersistenceException {
        JobDetail j1 = job("job-details1", "main-tests");
        JobDetail j2 = job("job-details2", "alt-tests");
        store.storeJob(j1, false);
        store.storeJob(j2, false);

        assertEquals(Set.of(j1.getKey()), jobKeys(store.getJobDetails(GroupMatcher.groupEquals("main-tests"))));
        assertEquals(Set.of(j1.getKey(), j2.getKey()), jobKeys(store.getJobDetails(GroupMatcher.groupEndsWith("-tests"))));
        assertEquals(Set.of(j1.getKey(), j2.getKey()), jobKeys(store.getJobDetails(GroupMatcher.anyGroup())));
        assertTrue(store.getJobDetails(GroupMatcher.groupEquals("sabbra-cadabra")).isEmpty());
    }

    @Test
    void getTriggersByGroupsShouldFilterByJobAndTriggerGroup() throws JobPersistenceException {
        JobDetail j1 = job("job-by-group1", "job-group-a");
        JobDetail j2 = job("job-by-group2", "job-group-b");
        OperableTrigger t1 = trigger("trigger-by-group1", "trigger-group-x", j1);
        OperableTrigger t2 = trigger("trigger-by-group2", "trigger-group-y", j1);
        OperableTrigger t3 = trigger("trigger-by-group3", "trigger-group-x", j2);
        store.storeJob(j1, false);
        store.storeJob(j2, false);
        for (OperableTrigger t : List.of(t1, t2, t3)) {
            store.storeTrigger(t, false);
        }

        assertEquals(Set.of(t1.getKey()), triggerKeys(store.getTriggersByJobAndTriggerGroup(
                GroupMatcher.groupEquals("job-group-a"), GroupMatcher.groupEquals("trigger-group-x"))));
        assertEquals(Set.of(t1.getKey(), t2.getKey()),
                triggerKeys(store.getTriggersByJobGroup(GroupMatcher.groupEquals("job-group-a"))));
        assertEquals(Set.of(t1.getKey(), t3.getKey()),
                triggerKeys(store.getTriggersByTriggerGroup(GroupMatcher.groupEquals("trigger-group-x"))));
        assertEquals(3, store.getTriggersByJobAndTriggerGroup(GroupMatcher.anyGroup(), GroupMatcher.anyGroup()).size());
        assertTrue(store.getTriggersByJobGroup(GroupMatcher.groupEquals("sabbra-cadabra")).isEmpty());
        assertTrue(store.getTriggersByJobAndTriggerGroup(
                GroupMatcher.groupEquals("job-group-b"), GroupMatcher.groupEquals("trigger-group-y")).isEmpty());
    }

    @Test
    void groupMatcherValueShouldBeTreatedLiterallyNotAsRegex() throws JobPersistenceException {
        JobDetail dotted = job("job-literal1", "a.b");
        JobDetail plain = job("job-literal2", "axb");
        JobDetail special = job("job-literal3", "c(d$");
        for (JobDetail j : List.of(dotted, plain, special)) {
            store.storeJob(j, false);
        }

        assertEquals(Set.of(dotted.getKey()), store.getJobKeys(GroupMatcher.groupStartsWith("a.")));
        assertEquals(Set.of(dotted.getKey()), store.getJobKeys(GroupMatcher.groupContains(".")));
        assertEquals(Set.of(dotted.getKey()), store.getJobKeys(GroupMatcher.groupEndsWith(".b")));
        assertEquals(Set.of(special.getKey()), store.getJobKeys(GroupMatcher.groupStartsWith("c(")));
        assertEquals(Set.of(special.getKey()), store.getJobKeys(GroupMatcher.groupEndsWith("d$")));
        assertTrue(store.getJobKeys(GroupMatcher.groupContains("\\E")).isEmpty());
    }

    @Test
    void removeJobsShouldReportWhetherAllJobsWereFound() throws JobPersistenceException {
        JobDetail j1 = job("job-remove1", "tests");
        JobDetail j2 = job("job-remove2", "tests");
        JobDetail j3 = job("job-remove3", "tests");
        for (JobDetail j : List.of(j1, j2, j3)) {
            store.storeJob(j, false);
        }

        assertTrue(store.removeJobs(List.of(j1.getKey(), j2.getKey())));
        assertFalse(store.removeJobs(List.of(new JobKey("missing", "tests"), j3.getKey())));
        assertEquals(0, store.getNumberOfJobs());
    }

    @Test
    void removeTriggersShouldReportWhetherAllTriggersWereFound() throws JobPersistenceException {
        JobDetail durableJob = JobBuilder.newJob(NoOpJob.class)
                .withIdentity("job-remove-triggers", "tests").storeDurably().build();
        OperableTrigger t1 = trigger("trigger-remove1", "tests", durableJob);
        OperableTrigger t2 = trigger("trigger-remove2", "tests", durableJob);
        OperableTrigger t3 = trigger("trigger-remove3", "tests", durableJob);
        store.storeJob(durableJob, false);
        for (OperableTrigger t : List.of(t1, t2, t3)) {
            store.storeTrigger(t, false);
        }

        assertTrue(store.removeTriggers(List.of(t1.getKey(), t2.getKey())));
        assertFalse(store.removeTriggers(List.of(new TriggerKey("missing", "tests"), t3.getKey())));
        assertEquals(0, store.getNumberOfTriggers());
    }

    private static JobDetail job(String name, String group) {
        return JobBuilder.newJob(NoOpJob.class).withIdentity(name, group).build();
    }

    private static OperableTrigger trigger(String name, String group, JobDetail job) {
        return (OperableTrigger) TriggerBuilder.newTrigger()
                .withIdentity(name, group)
                .forJob(job)
                .startAt(new Date(System.currentTimeMillis() + 3_600_000L))
                .withSchedule(SimpleScheduleBuilder.simpleSchedule().withIntervalInHours(1).repeatForever())
                .build();
    }

    private static Set<JobKey> jobKeys(List<JobDetail> jobs) {
        return jobs.stream().map(JobDetail::getKey).collect(Collectors.toSet());
    }

    private static Set<TriggerKey> triggerKeys(List<OperableTrigger> triggers) {
        return triggers.stream().map(Trigger::getKey).collect(Collectors.toSet());
    }

    public static class NoOpJob implements Job {
        @Override
        public void execute(JobExecutionContext context) {
        }
    }
}
