package com.netgrif.quartz.mongodb;


import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.JobDataMap;
import org.quartz.JobPersistenceException;

import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

public class JobDataConverterTest {

    private JobDataConverter converterBase64;
    private JobDataConverter converterPlain;
    private static final String BASE64 = "rO0ABXNyABFqYXZhLnV0aWwuSGFzaE1hcAUH2sHDFmDRAwACRgAKbG9hZEZhY3RvckkACXRocmVzaG9sZHhwP0AAAAAAAAx3CAAAABAAAAACdAADc3RydAADMTIzdAADZm9vc3IAM2NvbS5uZXRncmlmLnF1YXJ0ei5tb25nb2RiLkpvYkRhdGFDb252ZXJ0ZXJUZXN0JEZvbwAAAAAAAAABAgACTAADYmFydAA1TGNvbS9uZXRncmlmL3F1YXJ0ei9tb25nb2RiL0pvYkRhdGFDb252ZXJ0ZXJUZXN0JEJhcjtMAANzdHJ0ABJMamF2YS9sYW5nL1N0cmluZzt4cHNyADNjb20ubmV0Z3JpZi5xdWFydHoubW9uZ29kYi5Kb2JEYXRhQ29udmVydGVyVGVzdCRCYXIAAAAAAAAAAQIAAUwAA3N0cnEAfgAHeHB0AANhYmN0AANkZWZ4";

    @BeforeEach
    public void setUp() {
        converterBase64 = new JobDataConverter(true);
        converterPlain = new JobDataConverter(false);
    }

    @Test

    @DisplayName("empty job data doesn't modify the document")
    public void emptyJobDataDoesNotModifyTheDocument() throws JobPersistenceException {
        JobDataMap emptyJobDataMap = new JobDataMap();
        Document doc = new Document();

        converterBase64.toDocument(emptyJobDataMap, doc);
        assertEquals(0, doc.size());

        converterPlain.toDocument(emptyJobDataMap, doc);
        assertEquals(0, doc.size());
    }

    @Test

    @DisplayName("document without job data doesn't modify job data map")
    public void documentWithoutJobDataDoesNotModifyJobDataMap() throws JobPersistenceException {
        Document doc = new Document();
        doc.put("foo", "bar");
        doc.put("num", 123);
        JobDataMap jobDataMap = new JobDataMap();

        assertFalse(converterBase64.toJobData(doc, jobDataMap));
        assertEquals(0, jobDataMap.size());

        assertFalse(converterPlain.toJobData(doc, jobDataMap));
        assertEquals(0, jobDataMap.size());
    }

    @Test

    @DisplayName("base64 encode works")
    public void testBase64EncodeWorks() throws JobPersistenceException {
        JobDataMap jobDataMap = createJobDataWithSerializableContent();
        Document doc = new Document();

        converterBase64.toDocument(jobDataMap, doc);
        assertEquals(1, doc.size());
        assertEquals(BASE64, doc.get(Constants.JOB_DATA));
    }

    @Test

    @DisplayName("base64 decode works")
    public void testBase64DecodeWorks() throws JobPersistenceException {
        Document doc = new Document();
        doc.put(Constants.JOB_DATA, BASE64);
        JobDataMap jobDataMap = new JobDataMap();

        assertTrue(converterBase64.toJobData(doc, jobDataMap));
        assertEquals(2, jobDataMap.getWrappedMap().size());
        assertMapEquals(createJobDataWithSerializableContent().getWrappedMap(), jobDataMap.getWrappedMap());
    }

    @Test

    @DisplayName("base64 decode fails")
    public void testBase64DecodeFails() {
        Document doc = new Document();
        doc.put(Constants.JOB_DATA, 'a' + BASE64);
        JobDataMap jobDataMap = new JobDataMap();

        assertThrows(JobPersistenceException.class, () -> {
            converterBase64.toJobData(doc, jobDataMap);
        });
    }

    @Test

    @DisplayName("plain encode works")
    public void testPlainEncodeWorks() throws JobPersistenceException {
        JobDataMap jobDataMap = createJobDataWithSimpleContent();
        Document doc = new Document();

        converterPlain.toDocument(jobDataMap, doc);
        assertEquals(1, doc.size());
        assertMapEquals(createJobDataWithSimpleContent().getWrappedMap(), (Map)doc.get(Constants.JOB_DATA_PLAIN));
    }

    @Test

    @DisplayName("plain decode works")
    public void testPlainDecodeWorks() throws JobPersistenceException {
        Document doc = new Document();
        doc.put(Constants.JOB_DATA_PLAIN, createJobDataWithSimpleContent().getWrappedMap());
        JobDataMap jobDataMap = new JobDataMap();

        assertTrue(converterPlain.toJobData(doc, jobDataMap));
        assertEquals(2, jobDataMap.getWrappedMap().size());

        Map<String, Object> expectedMap = createJobDataWithSimpleContent().getWrappedMap();
        Map<String, Object> actualMap = jobDataMap.getWrappedMap();

        for (String key : expectedMap.keySet()) {
            Object expectedValue = expectedMap.get(key);
            Object actualValue = actualMap.get(key);

            if (expectedValue instanceof Map) {
                assertMapEquals((Map<?, ?>) expectedValue, (Map<?, ?>) actualValue);
            } else if (expectedValue instanceof List) {
                assertListsEqual((List<?>) expectedValue, (List<?>) actualValue);
            } else {
                assertEquals(expectedValue, actualValue);
            }
        }
    }



    @Test



    @DisplayName("plain decode falls back to base64")
    public void testPlainDecodeFallsBackToBase64() throws JobPersistenceException {
        Document doc = new Document();
        doc.put(Constants.JOB_DATA, BASE64);
        JobDataMap jobDataMap = new JobDataMap();

        assertTrue(converterPlain.toJobData(doc, jobDataMap));
        assertEquals(2, jobDataMap.getWrappedMap().size());
        assertMapEquals(createJobDataWithSerializableContent().getWrappedMap(), jobDataMap.getWrappedMap());
    }

    private JobDataMap createJobDataWithSerializableContent() {
        Foo foo = new Foo(new Bar("abc"), "def");
        Map<String, Object> map = new HashMap<>();
        map.put("foo", foo);
        map.put("str", "123");
        return new JobDataMap(map);
    }

    private JobDataMap createJobDataWithSimpleContent() {
        Map<String, Object> map = new HashMap<>();
        map.put("foo", "foo");
        Map<String, Object> barMap = new HashMap<>();
        barMap.put("one", 1);
        barMap.put("two", 2.0);
        barMap.put("list", new String[]{"a", "b", "c"});
        map.put("bar", barMap);
        return new JobDataMap(map);
    }

    // Explicit serialVersionUID keeps the serialized fixture independent of the compiler/JDK.
    static class Foo implements Serializable {
        private static final long serialVersionUID = 1L;

        Bar bar;
        String str;

        Foo(Bar bar, String str) {
            this.bar = bar;
            this.str = str;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Foo)) return false;
            Foo foo = (Foo) o;
            return Objects.equals(bar, foo.bar) && Objects.equals(str, foo.str);
        }

        @Override
        public int hashCode() {
            return Objects.hash(bar, str);
        }
    }

    static class Bar implements Serializable {
        private static final long serialVersionUID = 1L;

        String str;

        Bar(String str) {
            this.str = str;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Bar)) return false;
            return Objects.equals(str, ((Bar) o).str);
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(str);
        }
    }

    private void assertMapEquals(Map<?, ?> expectedMap, Map<?, ?> actualMap) {
        assertEquals(expectedMap.size(), actualMap.size());
        for (Object key : expectedMap.keySet()) {
            assertTrue(actualMap.containsKey(key));
            Object expectedValue = expectedMap.get(key);
            Object actualValue = actualMap.get(key);

            if (expectedValue instanceof Object[] && actualValue instanceof Object[]) {
                assertArrayEquals((Object[]) expectedValue, (Object[]) actualValue);
            } else if (expectedValue instanceof Map && actualValue instanceof Map) {
                assertMapEquals((Map<?, ?>) expectedValue, (Map<?, ?>) actualValue);
            } else {
                assertEquals(expectedValue, actualValue, "value of key " + key);
            }
        }
    }


    private void assertListsEqual(List<?> expectedList, List<?> actualList) {
        assertEquals(expectedList.size(), actualList.size());
        for (int i = 0; i < expectedList.size(); i++) {
            assertEquals(expectedList.get(i), actualList.get(i));
        }
    }
}
