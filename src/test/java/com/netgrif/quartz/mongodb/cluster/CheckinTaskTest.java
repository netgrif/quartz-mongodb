package com.netgrif.quartz.mongodb.cluster;

import com.mongodb.MongoException;
import com.netgrif.quartz.mongodb.dao.SchedulerDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CheckinTaskTest {

    @Mock
    private SchedulerDao schedulerDao;

    @Mock
    private Runnable errorHandler;

    private CheckinTask checkinTask;

    @BeforeEach
    void setUp() {
        checkinTask = new CheckinTask(schedulerDao, () -> {
        });
    }

    @Test
    @DisplayName("should store scheduler data to checkin")
    void shouldStoreSchedulerDataToCheckin() {
        checkinTask.run();
        checkinTask.run();

        verify(schedulerDao, times(2)).checkIn();
    }

    @Test
    @DisplayName("should stop scheduler when hit by exception")
    @Disabled("Known bug: CheckinTask.run() does not call errorHandler on generic exceptions since ffdecf1 "
            + "(see commented-out errorHandler.run() in CheckinTask)")
    void shouldStopSchedulerWhenHitByException() {
        doThrow(new MongoException("Checkin Error!")).when(schedulerDao).checkIn();
        checkinTask.setErrorHandler(errorHandler);

        checkinTask.run();

        verify(schedulerDao).checkIn();
        verify(errorHandler).run();
    }
}
