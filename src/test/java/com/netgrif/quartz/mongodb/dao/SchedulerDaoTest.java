package com.netgrif.quartz.mongodb.dao;

import com.netgrif.quartz.mongodb.Clocks;
import com.netgrif.quartz.mongodb.MongoHelper;
import com.netgrif.quartz.mongodb.cluster.Scheduler;
import com.netgrif.quartz.mongodb.util.Clock;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchedulerDaoTest {

    private static final String SCHEDULER_NAME = "TestSched";
    private static final String INSTANCE_ID = "TestID";
    private static final long CLUSTER_CHECKIN_INTERVAL_MILLIS = 5000L;

    private final Clock testClock = Clocks.incClock();

    @BeforeEach
    void setup() {
        MongoHelper.purgeCollections();
    }

    @Test
    @DisplayName("should have passed collection")
    void shouldHavePassedCollection() {
        SchedulerDao dao = createDao();

        assertSame(MongoHelper.getSchedulersColl(), dao.getCollection());
        assertEquals(SCHEDULER_NAME, dao.schedulerName);
        assertEquals(INSTANCE_ID, dao.instanceId);
        assertEquals(CLUSTER_CHECKIN_INTERVAL_MILLIS, dao.clusterCheckinIntervalMillis);
        assertSame(testClock, dao.clock);
    }

    @Test
    @DisplayName("should add new entry to collection")
    void shouldAddNewEntryToCollection() {
        AtomicInteger counter = new AtomicInteger(0);
        SchedulerDao dao = createDao(Clocks.incClock(counter));

        dao.checkIn();

        assertEquals(1, counter.get());
        assertEquals(1, MongoHelper.getCount("schedulers"));
        checkScheduler(dao, MongoHelper.getFirst("schedulers"), counter.get());
    }

    @Test
    @DisplayName("should find scheduler instance")
    void shouldFindSchedulerInstance() {
        SchedulerDao dao = createDao();
        String id = "id1";

        addEntry(id, 42L);

        assertNull(dao.findInstance("xxx"));

        Scheduler scheduler = dao.findInstance(id);

        assertEquals(SCHEDULER_NAME, scheduler.getName());
        assertEquals(100L, scheduler.getCheckinInterval());
        assertEquals(id, scheduler.getInstanceId());
        assertEquals(42L, scheduler.getLastCheckinTime());
    }

    @Test
    @DisplayName("should update checkin time")
    void shouldUpdateCheckinTime() {
        AtomicInteger counter = new AtomicInteger(0);
        SchedulerDao dao = createDao(Clocks.incClock(counter));

        dao.checkIn();
        dao.checkIn();

        assertEquals(2, counter.get());
        assertEquals(1, MongoHelper.getCount("schedulers"));
        checkScheduler(dao, MongoHelper.getFirst("schedulers"), 2);
    }

    @Test
    @DisplayName("should update only own entry")
    void shouldUpdateOnlyOwnEntry() {
        String id1 = "id1";
        String id2 = "id2";
        AtomicInteger id1Counter = new AtomicInteger(0);
        AtomicInteger id2Counter = new AtomicInteger(100);
        SchedulerDao dao1 = createDao(id1, Clocks.incClock(id1Counter));
        SchedulerDao dao2 = createDao(id2, Clocks.incClock(id2Counter));

        dao1.checkIn();
        dao2.checkIn();

        assertEquals(2, MongoHelper.getCount("schedulers"));

        dao2.checkIn();

        assertEquals(102, id2Counter.get());

        Document entry1 = MongoHelper.getFirst("schedulers", Map.<String, Object>of("instanceId", id1));
        Document entry2 = MongoHelper.getFirst("schedulers", Map.<String, Object>of("instanceId", id2));

        checkScheduler(dao1, entry1, id1, id1Counter.get());
        checkScheduler(dao2, entry2, id2, id2Counter.get());
    }

    @Test
    @DisplayName("should remove selected entry")
    void shouldRemoveSelectedEntry() {
        String id1 = "id1";
        String id2 = "id2";
        String id3 = "id3";
        SchedulerDao dao = createDao(id1, testClock);

        // Create entries for three scheduler instances
        addEntry(id1, 1);
        addEntry(id2, 2);
        addEntry(id3, 3);

        // Remove non-existing does nothing
        assertFalse(dao.remove("x-id", 1));
        assertEquals(3, MongoHelper.getCount("schedulers"));
        assertFalse(dao.remove("id1", 4));
        assertEquals(3, MongoHelper.getCount("schedulers"));

        // Remove the first one
        assertTrue(dao.remove(id2, 2));
        assertEquals(List.of("id1", "id3"), instanceIds());

        // Remove the second one
        assertTrue(dao.remove(id1, 1));
        assertEquals(List.of("id3"), instanceIds());

        // Remove the last one
        assertTrue(dao.remove(id3, 3));
        assertEquals(0, MongoHelper.getCount("schedulers"));
    }

    @Test
    @DisplayName("should return empty list of entries")
    void shouldReturnEmptyListOfEntries() {
        SchedulerDao dao = createDao();

        assertTrue(dao.getAllByCheckinTime().isEmpty());
    }

    @Test
    @DisplayName("should return entries in ascending ordered by last checkin time")
    void shouldReturnEntriesInAscendingOrderedByLastCheckinTime() {
        addEntry("i1", 3);
        addEntry("i2", 1);
        addEntry("i3", 2);
        SchedulerDao dao = createDao();

        List<Scheduler> schedulers = dao.getAllByCheckinTime();

        assertEquals(3, schedulers.size());
        assertEquals(List.of(SCHEDULER_NAME, SCHEDULER_NAME, SCHEDULER_NAME),
                schedulers.stream().map(Scheduler::getName).collect(Collectors.toList()));
        assertEquals(List.of(100L, 100L, 100L),
                schedulers.stream().map(Scheduler::getCheckinInterval).collect(Collectors.toList()));
        assertEquals(List.of("i2", "i3", "i1"),
                schedulers.stream().map(Scheduler::getInstanceId).collect(Collectors.toList()));
        assertEquals(List.of(1L, 2L, 3L),
                schedulers.stream().map(Scheduler::getLastCheckinTime).collect(Collectors.toList()));
    }

    private static List<String> instanceIds() {
        return MongoHelper.findAll("schedulers").stream()
                .map(doc -> doc.getString("instanceId"))
                .collect(Collectors.toList());
    }

    private static void addEntry(String id, long checkinTime) {
        MongoHelper.addScheduler(new Document()
                .append(SchedulerDao.SCHEDULER_NAME_FIELD, SCHEDULER_NAME)
                .append(SchedulerDao.INSTANCE_ID_FIELD, id)
                .append(SchedulerDao.CHECKIN_INTERVAL_FIELD, 100L)
                .append(SchedulerDao.LAST_CHECKIN_TIME_FIELD, checkinTime));
    }

    private SchedulerDao createDao() {
        return createDao(testClock);
    }

    private static SchedulerDao createDao(Clock clock) {
        return createDao(INSTANCE_ID, clock);
    }

    private static SchedulerDao createDao(String id, Clock clock) {
        SchedulerDao dao = new SchedulerDao(MongoHelper.getSchedulersColl(),
                SCHEDULER_NAME, id, CLUSTER_CHECKIN_INTERVAL_MILLIS, clock);
        dao.createIndex();
        return dao;
    }

    private static void checkScheduler(SchedulerDao dao, Document entry, long expectedTimeMillis) {
        checkScheduler(dao, entry, INSTANCE_ID, expectedTimeMillis);
    }

    private static void checkScheduler(SchedulerDao dao, Document entry, String expectedId, long expectedTimeMillis) {
        assertEquals(SCHEDULER_NAME, entry.get("schedulerName"));
        assertEquals(expectedId, entry.get("instanceId"));
        assertEquals(dao.clusterCheckinIntervalMillis, ((Number) entry.get("checkinInterval")).longValue());
        assertEquals(expectedTimeMillis, ((Number) entry.get("lastCheckinTime")).longValue());
    }
}
