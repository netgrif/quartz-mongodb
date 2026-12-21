package com.netgrif.quartz.mongodb.trigger;

import com.netgrif.quartz.mongodb.JobDataConverter;
import com.netgrif.quartz.mongodb.dao.JobDao;
import com.netgrif.quartz.mongodb.util.Keys;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.quartz.JobPersistenceException;
import org.quartz.impl.triggers.SimpleTriggerImpl;
import org.quartz.spi.OperableTrigger;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TriggerConverterTest {

    private static final String JOB_ID = "57a6d36dee7825134cf47308";

    @Mock
    private JobDao jobDao;

    private TriggerConverter converter;

    @BeforeEach
    void setUp() {
        converter = new TriggerConverter(jobDao, new JobDataConverter(true));
    }

    @Test
    @DisplayName("should return null when job of trigger is gone")
    void shouldReturnNullWhenJobOfTriggerIsGone() throws JobPersistenceException {
        Document doc = createTriggerDoc();
        when(jobDao.getById(JOB_ID)).thenReturn(null);

        OperableTrigger trigger = converter.toTrigger(doc);

        assertNull(trigger);
        verify(jobDao).getById(JOB_ID);
    }

    @Test
    @DisplayName("should convert document to trigger")
    void shouldConvertDocumentToTrigger() throws JobPersistenceException {
        Document jobDoc = new Document(Keys.KEY_NAME, "job key")
                .append(Keys.KEY_GROUP, "job group");
        Document triggerDoc = createTriggerDoc();
        when(jobDao.getById(JOB_ID)).thenReturn(jobDoc);

        SimpleTriggerImpl trigger = (SimpleTriggerImpl) converter.toTrigger(triggerDoc);

        assertNotNull(trigger);
        assertDoesNotThrow(trigger::validate);
        assertEquals("tkey", trigger.getKey().getName());
        assertEquals("tgroup", trigger.getKey().getGroup());
        assertEquals("trigger desc", trigger.getDescription());
        assertEquals("fire instance id", trigger.getFireInstanceId());
        assertEquals("job key", trigger.getJobKey().getName());
        assertEquals("job group", trigger.getJobKey().getGroup());
        assertEquals(10, trigger.getStartTime().getTime());
        assertEquals(11, trigger.getEndTime().getTime());
        assertEquals(1, trigger.getPreviousFireTime().getTime());
        assertEquals(2, trigger.getNextFireTime().getTime());
        assertEquals(0, trigger.getMisfireInstruction());
        assertEquals(5, trigger.getPriority());
        assertEquals("test calendar", trigger.getCalendarName());
        assertEquals(10, trigger.getRepeatCount());
        assertEquals(400L, trigger.getRepeatInterval());
        assertEquals(3, trigger.getTimesTriggered());
        assertEquals(1, trigger.getJobDataMap().size());
        assertEquals("my message", trigger.getJobDataMap().getString("trg param"));
        verify(jobDao).getById(JOB_ID);
    }

    private static Document createTriggerDoc() {
        return new Document()
                .append("_id", "57a6d36dee7825134cf47309")
                .append("state", "waiting")
                .append("calendarName", "test calendar")
                .append("class", "org.quartz.impl.triggers.SimpleTriggerImpl")
                .append("description", "trigger desc")
                .append("fireInstanceId", "fire instance id")
                .append("jobId", JOB_ID)
                .append("keyName", "tkey")
                .append("keyGroup", "tgroup")
                .append("misfireInstruction", 0)
                .append("startTime", new Date(10))
                .append("endTime", new Date(11))
                .append("previousFireTime", new Date(1))
                .append("nextFireTime", new Date(2))
                .append("finalFireTime", new Date(3))
                .append("jobData", "rO0ABXNyABFqYXZhLnV0aWwuSGFzaE1hcAUH2sHDFmDRAwACRgAKbG9hZEZhY3RvckkACXRocmVzaG9sZHhwP0AAAAAAAAx3CAAAABAAAAABdAAJdHJnIHBhcmFtdAAKbXkgbWVzc2FnZXg=")
                .append("priority", 5)
                .append("repeatCount", 10)
                .append("repeatInterval", 400L)
                .append("timesTriggered", 3);
    }
}
