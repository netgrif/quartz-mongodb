package com.netgrif.quartz.mongodb.dao;

import com.netgrif.quartz.mongodb.MongoHelper;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.Calendar;
import org.quartz.JobPersistenceException;
import org.quartz.impl.calendar.DailyCalendar;

import java.util.List;

import static com.netgrif.quartz.mongodb.dao.CalendarDao.CALENDAR_NAME;
import static com.netgrif.quartz.mongodb.dao.CalendarDao.CALENDAR_SERIALIZED_OBJECT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalendarDaoTest {

    private final CalendarDao dao = new CalendarDao(MongoHelper.getCalendarsColl());

    @BeforeEach
    void setup() {
        dao.createIndex();
        MongoHelper.purgeCollections();
    }

    @Test
    @DisplayName("should store given calendar")
    void shouldStoreGivenCalendar() throws JobPersistenceException {
        String name = "my cal";
        DailyCalendar calendar = new DailyCalendar("10:15", "10:30");

        dao.store(name, calendar);
        Document stored = MongoHelper.getFirst("calendars");

        assertNotNull(stored);
        assertEquals(name, stored.getString(CALENDAR_NAME));
        assertNotNull(stored.get(CALENDAR_SERIALIZED_OBJECT));
    }

    @Test
    @DisplayName("should return null when calendar name is null")
    void shouldReturnNullWhenCalendarNameIsNull() throws JobPersistenceException {
        assertNull(dao.retrieveCalendar(null));
    }

    @Test
    @DisplayName("should return null when there is no such calendar")
    void shouldReturnNullWhenThereIsNoSuchCalendar() throws JobPersistenceException {
        assertNull(dao.retrieveCalendar("aoeu"));
    }

    @Test
    @DisplayName("should retrieve stored calendar")
    void shouldRetrieveStoredCalendar() throws JobPersistenceException {
        String name = "my cal";
        DailyCalendar calendar = new DailyCalendar("10:15", "10:30");

        dao.store(name, calendar);
        Calendar stored = dao.retrieveCalendar(name);

        // This comparison is not fantastic, but better than nothing:
        assertEquals(calendar.toString(), stored.toString());
    }

    @Test
    @DisplayName("should return calendar names")
    void shouldReturnCalendarNames() throws JobPersistenceException {
        String nameFirst = "first";
        String nameSecond = "second";

        for (String name : List.of(nameFirst, nameSecond)) {
            dao.store(name, new DailyCalendar("10:15", "10:30"));
        }
        List<String> calendarNames = dao.retrieveCalendarNames();

        assertEquals(2, calendarNames.size());
        assertTrue(calendarNames.contains(nameFirst));
        assertTrue(calendarNames.contains(nameSecond));
    }
}
