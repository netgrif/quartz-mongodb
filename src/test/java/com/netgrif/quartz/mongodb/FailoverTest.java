package com.netgrif.quartz.mongodb;

import com.netgrif.quartz.mongodb.util.Keys;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.quartz.Scheduler;

import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FailoverTest {

    private static final long QUARTZ_FINISH_WAITTIME_SECS = 2L;
    private static final ObjectId JOB_ID = new ObjectId("00000000ee78252adaba4534");
    private static final Date FIRE_TIME = new Date(1462820481910L);

    static final CountDownLatch job2RunSignaler = new CountDownLatch(1);
    static final CountDownLatch job3RunSignaler = new CountDownLatch(1);
    static final CountDownLatch job4RunSignaler = new CountDownLatch(3);
    static final CountDownLatch job5RunSignaler = new CountDownLatch(1);
    static final CountDownLatch job6RunSignaler = new CountDownLatch(3);
    static final CountDownLatch job7RunSignaler = new CountDownLatch(3);

    @BeforeEach
    void setup() {
        MongoHelper.purgeCollections();
    }

    @Test
    @DisplayName("should execute one shot trigger only once")
    void shouldExecuteOneShotTriggerOnlyOnce() throws Exception {
        // Should remove own, one-shot triggers during startup.
        // This is needed, because otherwise there would be no way
        // to distinguish between own long-running jobs and own dead jobs.
        insertScheduler("single-node");
        insertJob(DeadJob1.class, false);
        insertOneshotTrigger(FIRE_TIME);
        insertTriggerLock("single-node");
        List<Scheduler> cluster = QuartzHelper.createCluster("single-node");

        TimeUnit.SECONDS.sleep(QUARTZ_FINISH_WAITTIME_SECS);

        assertEquals(0, MongoHelper.getCount("triggers"));
        assertEquals(0, MongoHelper.getCount("locks"));
        QuartzHelper.shutdown(cluster);
    }

    @Test
    @DisplayName("should reexecute other trigger from failed execution")
    void shouldReexecuteOtherTriggerFromFailedExecution() throws Exception {
        // Case: checks that time-based recurring trigger (has next fire time)
        // from dead-node is picked up for execution.
        insertScheduler("dead-node");
        insertJob(DeadJob2.class, false);
        insertCalendarIntervalTrigger();
        insertTriggerLock("dead-node");

        List<Scheduler> cluster = QuartzHelper.createCluster("single-node");
        job2RunSignaler.await(2, TimeUnit.SECONDS);

        assertEquals(0, job2RunSignaler.getCount());
        TimeUnit.SECONDS.sleep(QUARTZ_FINISH_WAITTIME_SECS); // let Quartz finish job
        QuartzHelper.shutdown(cluster);
    }

    @Test
    @DisplayName("should recover own one shot trigger")
    void shouldRecoverOwnOneShotTrigger() throws Exception {
        // Case: own, one-shot trigger whose job requests recovery should be run again.
        insertScheduler("single-node");
        insertJob(DeadJob3.class, true);
        insertOneshotTrigger(FIRE_TIME);
        insertTriggerLock("single-node");

        List<Scheduler> cluster = QuartzHelper.createCluster("single-node");
        job3RunSignaler.await(2, TimeUnit.SECONDS);

        assertEquals(0, job3RunSignaler.getCount());
        TimeUnit.SECONDS.sleep(QUARTZ_FINISH_WAITTIME_SECS); // let Quartz finish job
        assertAllRemoved();
        QuartzHelper.shutdown(cluster);
    }

    @Test
    @DisplayName("should recover own repeating trigger")
    void shouldRecoverOwnRepeatingTrigger() throws Exception {
        // Case: own, repeating trigger whose job requests recovery should be run times_left + 1 times.
        insertScheduler("single-node");
        insertJob(DeadJob4.class, true);
        insertTriggerLock("single-node");
        insertRepeatingTrigger();

        List<Scheduler> cluster = QuartzHelper.createCluster("single-node");
        job4RunSignaler.await(5, TimeUnit.SECONDS);

        assertEquals(0, job4RunSignaler.getCount());
        TimeUnit.SECONDS.sleep(QUARTZ_FINISH_WAITTIME_SECS); // let Quartz finish job
        assertAllRemoved();
        QuartzHelper.shutdown(cluster);
    }

    @Test
    @DisplayName("should recover dead node one shot trigger")
    void shouldRecoverDeadNodeOneShotTrigger() throws Exception {
        // Case: other node's, one-shot trigger whose job requests recovery should be run again.
        insertScheduler("dead-node");
        insertJob(DeadJob5.class, true);
        insertOneshotTrigger(FIRE_TIME);
        insertTriggerLock("dead-node");

        List<Scheduler> cluster = QuartzHelper.createCluster("single-node");
        job5RunSignaler.await(2, TimeUnit.SECONDS);

        assertEquals(0, job5RunSignaler.getCount());
        TimeUnit.SECONDS.sleep(QUARTZ_FINISH_WAITTIME_SECS); // let Quartz finish job
        assertAllRemoved();
        QuartzHelper.shutdown(cluster);
    }

    @Test
    @DisplayName("should recover dead node repeating trigger")
    void shouldRecoverDeadNodeRepeatingTrigger() throws Exception {
        // Case: other node's, repeating trigger whose job requests recovery
        // should be run times_left + 1 times.
        insertScheduler("dead-node");
        insertJob(DeadJob6.class, true);
        insertTriggerLock("dead-node");
        insertRepeatingTrigger();

        List<Scheduler> cluster = QuartzHelper.createCluster("single-node");
        job6RunSignaler.await(5, TimeUnit.SECONDS);

        assertEquals(0, job6RunSignaler.getCount());
        TimeUnit.SECONDS.sleep(QUARTZ_FINISH_WAITTIME_SECS); // let Quartz finish job
        assertAllRemoved();
        QuartzHelper.shutdown(cluster);
    }

    @Test
    @DisplayName("should recover dead node repeating trigger by any node")
    void shouldRecoverDeadNodeRepeatingTriggerByAnyNode() throws Exception {
        // Case: other node's, repeating trigger whose job requests recovery
        // should be run times_left + 1 times, when cluster consists of more than one node.
        insertScheduler("dead-node");
        insertJob(DeadJob7.class, true);
        insertTriggerLock("dead-node");
        insertRepeatingTrigger();

        List<Scheduler> cluster = QuartzHelper.createCluster("live-one", "live-two");
        job7RunSignaler.await(5, TimeUnit.SECONDS);

        assertEquals(0, job7RunSignaler.getCount());
        TimeUnit.SECONDS.sleep(QUARTZ_FINISH_WAITTIME_SECS); // let Quartz finish job
        assertAllRemoved();
        QuartzHelper.shutdown(cluster);
    }

    private static void assertAllRemoved() {
        assertEquals(0, MongoHelper.getCount("triggers"));
        assertEquals(0, MongoHelper.getCount("jobs"));
        assertEquals(0, MongoHelper.getCount("locks"));
    }

    private static void insertScheduler(String id) {
        MongoHelper.addScheduler(new Document()
                .append("instanceId", id)
                .append("schedulerName", "test cluster")
                .append("lastCheckinTime", 1462806352702L)
                .append("checkinInterval", 7500L));
    }

    private static void insertJob(Class<? extends Job> jobClass, boolean recover) {
        MongoHelper.addJob(new Document()
                .append("_id", JOB_ID)
                .append("keyName", "job")
                .append("keyGroup", "g1")
                .append("jobDescription", null)
                .append("jobClass", jobClass.getName())
                .append("durability", false)
                .append("requestsRecovery", recover));
    }

    private static Document commonTriggerData() {
        return new Document()
                .append("state", "waiting")
                .append("calendarName", null)
                .append("description", null)
                .append("endTime", null)
                .append("fireInstanceId", null)
                .append("jobId", JOB_ID)
                .append("keyName", "t1")
                .append("keyGroup", "g1")
                .append("misfireInstruction", 0)
                .append("nextFireTime", null)
                .append("priority", 5)
                .append("timesTriggered", 1);
    }

    private static void insertCalendarIntervalTrigger() {
        MongoHelper.addTrigger(commonTriggerData()
                .append("class", "org.quartz.impl.triggers.CalendarIntervalTriggerImpl")
                .append("startTime", FIRE_TIME)
                .append("previousFireTime", FIRE_TIME)
                .append("nextFireTime", new Date(1462820483910L))
                .append("finalFireTime", null)
                .append("repeatIntervalUnit", "SECOND")
                .append("repeatInterval", 2));
    }

    private static void insertSimpleTrigger(Date fireTime, Object finalFireTime, long repeatInterval, int repeatCount) {
        MongoHelper.addTrigger(commonTriggerData()
                .append("class", "org.quartz.impl.triggers.SimpleTriggerImpl")
                .append("startTime", fireTime)
                .append("previousFireTime", fireTime)
                .append("nextFireTime", null)
                .append("finalFireTime", finalFireTime)
                .append("repeatCount", repeatCount)
                .append("repeatInterval", repeatInterval));
    }

    /**
     * Inserts trigger that has no next fire time.
     */
    private static void insertOneshotTrigger(Date fireTime) {
        insertSimpleTrigger(fireTime, null, 0, 0);
    }

    private static void insertRepeatingTrigger() {
        long repeatInterval = 1000L;
        int repeatCount = 2;
        Date fireTime = new Date();
        long finalFireTime = fireTime.getTime() + (repeatInterval * (repeatCount + 1));
        insertSimpleTrigger(fireTime, finalFireTime, repeatInterval, repeatCount);
    }

    private static void insertTriggerLock(String instanceId) {
        MongoHelper.addLock(new Document()
                .append(Keys.LOCK_TYPE, Keys.LockType.t.name())
                .append(Keys.KEY_GROUP, "g1")
                .append(Keys.KEY_NAME, "t1")
                .append(Constants.LOCK_INSTANCE_ID, instanceId)
                .append(Constants.LOCK_TIME, FIRE_TIME));
    }

    public static class DeadJob1 implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            System.out.println("Executing DeadJob1");
            throw new IllegalStateException("Should not be executed!");
        }
    }

    public static class DeadJob2 implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            System.out.println("Executing DeadJob2");
            if (ctx.isRecovering()) {
                throw new IllegalStateException("Should not be in recovering state!");
            }
            job2RunSignaler.countDown();
        }
    }

    public static class DeadJob3 implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            System.out.println("Executing DeadJob3");
            if (!ctx.isRecovering()) {
                throw new IllegalStateException("Should be in recovering state!");
            }
            job3RunSignaler.countDown();
        }
    }

    public static class DeadJob4 implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            System.out.println("Executing DeadJob4. Recovering: " + ctx.isRecovering() + ", refire count: " + ctx.getRefireCount());
            job4RunSignaler.countDown();
        }
    }

    public static class DeadJob5 implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            System.out.println("Executing DeadJob5");
            if (!ctx.isRecovering()) {
                throw new IllegalStateException("Should be in recovering state!");
            }
            job5RunSignaler.countDown();
        }
    }

    public static class DeadJob6 implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            System.out.println("Executing DeadJob6. Recovering: " + ctx.isRecovering() + ", refire count: " + ctx.getRefireCount());
            job6RunSignaler.countDown();
        }
    }

    public static class DeadJob7 implements Job {
        @Override
        public void execute(JobExecutionContext ctx) {
            System.out.println("Executing DeadJob7. Recovering: " + ctx.isRecovering() + ", refire count: " + ctx.getRefireCount());
            job7RunSignaler.countDown();
        }
    }
}
