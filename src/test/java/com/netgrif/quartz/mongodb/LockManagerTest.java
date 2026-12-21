package com.netgrif.quartz.mongodb;

import com.mongodb.MongoWriteException;
import com.mongodb.ServerAddress;
import com.mongodb.WriteError;
import com.netgrif.quartz.mongodb.dao.LocksDao;
import com.netgrif.quartz.mongodb.util.ExpiryCalculator;
import org.bson.BsonDocument;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.quartz.TriggerKey;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LockManagerTest {

    private static final TriggerKey TKEY = new TriggerKey("n1", "g1");

    @Mock
    private LocksDao locksDao;

    @Mock
    private ExpiryCalculator expiryCalc;

    private LockManager manager;

    @BeforeEach
    void setup() {
        manager = new LockManager(locksDao, expiryCalc);
    }

    private static MongoWriteException newWriteException() {
        return new MongoWriteException(
                new WriteError(42, "Just no!", BsonDocument.parse("{}")),
                new ServerAddress());
    }

    @Test
    @DisplayName("try lock should lock trigger when have no locks")
    void tryLockShouldLockTriggerWhenHaveNoLocks() {
        assertTrue(manager.tryLock(TKEY));
        verify(locksDao).lockTrigger(TKEY);
    }

    @Test
    @DisplayName("try lock cannot get existing lock for expiration check")
    void tryLockCannotGetExistingLockForExpirationCheck() {
        doThrow(newWriteException()).when(locksDao).lockTrigger(TKEY);

        assertFalse(manager.tryLock(TKEY));
        verify(locksDao).lockTrigger(TKEY);
    }

    @Test
    @DisplayName("should not relock when lock is not found")
    void shouldNotRelockWhenLockIsNotFound() {
        when(locksDao.findTriggerLock(TKEY)).thenReturn(null);

        assertFalse(manager.relockExpired(TKEY));
        verify(locksDao).findTriggerLock(TKEY);
    }

    @Test
    @DisplayName("should not relock valid lock")
    void shouldNotRelockValidLock() {
        Document existingLock = new Document();
        when(locksDao.findTriggerLock(TKEY)).thenReturn(existingLock);
        when(expiryCalc.isTriggerLockExpired(existingLock)).thenReturn(false);

        boolean relocked = manager.relockExpired(TKEY);

        assertFalse(relocked);
        verify(locksDao, never()).lockTrigger(any(TriggerKey.class));
        verify(locksDao).findTriggerLock(TKEY);
        verify(expiryCalc).isTriggerLockExpired(existingLock);
    }

    @ParameterizedTest(name = "should relock expired lock (relock returns {0})")
    @ValueSource(booleans = {false, true})
    void shouldRelockExpiredLock(boolean expectedResult) {
        Date lockTime = new Date(123);
        Document existingLock = new Document(Constants.LOCK_TIME, lockTime);
        when(locksDao.findTriggerLock(TKEY)).thenReturn(existingLock);
        when(expiryCalc.isTriggerLockExpired(existingLock)).thenReturn(true);
        when(locksDao.relock(TKEY, lockTime)).thenReturn(expectedResult);

        boolean relocked = manager.relockExpired(TKEY);

        assertEquals(expectedResult, relocked);
        verify(locksDao, never()).lockTrigger(any(TriggerKey.class));
        verify(locksDao).relock(TKEY, lockTime);
    }
}
