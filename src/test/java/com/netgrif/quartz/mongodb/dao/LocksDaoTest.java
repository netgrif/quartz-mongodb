package com.netgrif.quartz.mongodb.dao;

import com.mongodb.MongoWriteException;
import com.netgrif.quartz.mongodb.Clocks;
import com.netgrif.quartz.mongodb.MongoHelper;
import com.netgrif.quartz.mongodb.util.Clock;
import com.netgrif.quartz.mongodb.util.Keys;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.TriggerKey;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocksDaoTest {

    private static final String INSTANCE_ID = "locksDaoTestId";

    private final Clock testClock = Clocks.incClock();

    @BeforeEach
    void setup() {
        MongoHelper.purgeCollections();
    }

    @Test
    @DisplayName("should have passed collection and instanceId")
    void shouldHavePassedCollectionAndInstanceId() {
        LocksDao dao = createDao();

        assertEquals(INSTANCE_ID, dao.instanceId);
        assertSame(MongoHelper.getLocksColl(), dao.getCollection());
    }

    @Test
    @DisplayName("should lock trigger")
    void shouldLockTrigger() {
        LocksDao dao = createDao(Clocks.incClock());
        TriggerKey tkey = new TriggerKey("n1", "g1");

        dao.lockTrigger(tkey);

        assertOneLock(INSTANCE_ID, 1);
    }

    @Test
    @DisplayName("should throw an exception when locking trigger again")
    void shouldThrowAnExceptionWhenLockingTriggerAgain() {
        // There should be no possibility to lock a trigger again.
        LocksDao dao = createDao();
        TriggerKey triggerKey = new TriggerKey("n1", "g1");

        assertDoesNotThrow(() -> dao.lockTrigger(triggerKey));

        assertThrows(MongoWriteException.class, () -> dao.lockTrigger(triggerKey));
        List<Document> locks = findAllLocks();
        assertEquals(1, locks.size());
        assertEquals("n1", locks.get(0).get(Keys.KEY_NAME));
        assertEquals("g1", locks.get(0).get(Keys.KEY_GROUP));
    }

    @Test
    @DisplayName("should relock trigger when found")
    void shouldRelockTriggerWhenFound() {
        AtomicInteger counter = new AtomicInteger(0);
        Clock clock = Clocks.incClock(counter);
        String otherId = "defunct scheduler";
        TriggerKey triggerKey = new TriggerKey("n1", "g1");

        // Lock using other scheduler in time "1"
        createDao(clock, otherId).lockTrigger(triggerKey);

        assertOneLock(otherId, 1);
        assertEquals(1, counter.get());

        // Using the new scheduler relock lock with time "1"
        boolean relocked = createDao(clock).relock(triggerKey, new Date(counter.get()));

        assertTrue(relocked);
        // Still one lock, but with updated owner and time
        assertOneLock(INSTANCE_ID, 2);
        assertEquals(2, counter.get());
    }

    @Test
    @DisplayName("should not relock when already changed")
    void shouldNotRelockWhenAlreadyChanged() {
        // Don't relock when other scheduler have already done that.
        AtomicInteger counter = new AtomicInteger(0);
        Clock clock = Clocks.incClock(counter);
        TriggerKey tkey = new TriggerKey("n1", "g1");
        String otherId = "defunct scheduler";
        LocksDao otherDao = createDao(clock, otherId);

        // Lock using other scheduler in time 1
        otherDao.lockTrigger(tkey);

        // Update the lock with new time 2
        assertTrue(otherDao.relock(tkey, new Date(counter.get())));
        assertEquals(2, counter.get());

        // Using the new scheduler try to relock with old time 1
        boolean relocked = createDao(clock).relock(tkey, new Date(counter.get() - 1));

        assertFalse(relocked);
        // Still one lock, updated be previous scheduler
        assertOneLock(otherId, 2);
        assertEquals(3, counter.get());
    }

    private LocksDao createDao() {
        return createDao(testClock);
    }

    private static LocksDao createDao(Clock clock) {
        return createDao(clock, INSTANCE_ID);
    }

    private static LocksDao createDao(Clock clock, String id) {
        LocksDao dao = new LocksDao(MongoHelper.getLocksColl(), clock, id);
        dao.createIndex(true);
        return dao;
    }

    private static List<Document> findAllLocks() {
        return new ArrayList<>(MongoHelper.findAll("locks"));
    }

    private static void assertLock(Document lock, String instanceId, long time) {
        assertEquals(Keys.LockType.t.name(), lock.get(Keys.LOCK_TYPE));
        assertEquals("n1", lock.get(Keys.KEY_NAME));
        assertEquals("g1", lock.get(Keys.KEY_GROUP));
        assertEquals(instanceId, lock.get("instanceId"));
        assertEquals(time, lock.getDate("time").getTime());
    }

    private static void assertOneLock(String instanceId, long time) {
        List<Document> locks = findAllLocks();
        assertEquals(1, locks.size());
        assertLock(locks.get(0), instanceId, time);
    }
}
