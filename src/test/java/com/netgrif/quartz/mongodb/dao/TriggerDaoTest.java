package com.netgrif.quartz.mongodb.dao;

import com.netgrif.quartz.mongodb.MongoHelper;
import com.netgrif.quartz.mongodb.trigger.TriggerConverter;
import com.netgrif.quartz.mongodb.util.Keys;
import com.netgrif.quartz.mongodb.util.QueryHelper;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.TriggerKey;
import org.quartz.impl.triggers.SimpleTriggerImpl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.netgrif.quartz.mongodb.Constants.STATE_ERROR;
import static com.netgrif.quartz.mongodb.Constants.STATE_PAUSED;
import static com.netgrif.quartz.mongodb.Constants.STATE_WAITING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class TriggerDaoTest {

    private static final TriggerKey TRIGGER_KEY = new TriggerKey("name", "default");

    private final TriggerDao triggerDao = new TriggerDao(MongoHelper.getTriggersColl(),
            new QueryHelper(),
            mock(TriggerConverter.class));

    @BeforeEach
    void setup() {
        triggerDao.createIndex();
        MongoHelper.purgeCollections();
    }

    @Test
    @DisplayName("should create index for triggers")
    void shouldCreateIndexForTriggers() {
        Map<String, Document> indices = MongoHelper.getTriggersColl().listIndexes()
                .into(new ArrayList<>())
                .stream()
                .collect(Collectors.toMap(idx -> idx.getString("name"), idx -> idx));

        // contains default _id index
        assertEquals(2, indices.size()); // id and key-group
        assertTrue(indices.containsKey("_id_"));

        // has trigger key-group index
        Document idx = indices.get("keyGroup_1_keyName_1");
        assertEquals(true, idx.get("unique"));
        assertEquals(new Document("keyGroup", 1).append("keyName", 1), idx.get("key", Document.class));
        assertEquals(List.of("keyGroup", "keyName"), new ArrayList<>(idx.get("key", Document.class).keySet()));
    }

    @Test
    @DisplayName("should transfer trigger state if trigger is in specified state")
    void shouldTransferTriggerStateIfTriggerIsInSpecifiedState() {
        insertWaitingTrigger(TRIGGER_KEY);

        triggerDao.transferState(TRIGGER_KEY, STATE_WAITING, STATE_ERROR);

        assertEquals(STATE_ERROR, triggerDao.getState(TRIGGER_KEY));
    }

    @Test
    @DisplayName("should not transfer state if trigger has different state already")
    void shouldNotTransferStateIfTriggerHasDifferentStateAlready() {
        insertWaitingTrigger(TRIGGER_KEY);

        triggerDao.transferState(TRIGGER_KEY, STATE_PAUSED, STATE_ERROR);

        assertEquals(STATE_WAITING, triggerDao.getState(TRIGGER_KEY));
    }

    @Test
    @DisplayName("should create trigger if it not exists")
    void shouldCreateTriggerIfItNotExists() {
        TriggerKey triggerKey = new TriggerKey("test-replace-nonexisting", "tests");

        triggerDao.replace(triggerKey, createSimpleTriggerData(triggerKey));

        assertTrue(triggerDao.exists(Keys.toFilter(triggerKey)));
    }

    private static Document createSimpleTriggerData(TriggerKey key) {
        return new Document()
                .append("state", STATE_WAITING)
                .append("keyName", key.getName())
                .append("keyGroup", key.getGroup())
                .append("class", SimpleTriggerImpl.class.getName());
    }

    private static void insertWaitingTrigger(TriggerKey key) {
        MongoHelper.addTrigger(createSimpleTriggerData(key));
    }
}
