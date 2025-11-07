package com.cs6650.kvcommon.model;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class KVEntryTest {

    @Test
    public void testKVEntryCreation() {
        KVEntry entry = new KVEntry("testKey", "testValue");

        assertEquals("testKey", entry.getKey());
        assertEquals("testValue", entry.getValue());
        assertEquals(1, entry.getVersion());
        assertNotNull(entry.getTimestamp());
    }

    @Test
    public void testVersionComparison() {
        KVEntry entry1 = new KVEntry("key1", "value1");
        entry1.incrementVersion(); // version = 2

        KVEntry entry2 = new KVEntry("key1", "value2"); // version = 1

        assertTrue(entry1.isNewerThan(entry2),
                "Entry with version 2 should be newer than version 1");
        assertFalse(entry2.isNewerThan(entry1),
                "Entry with version 1 should not be newer than version 2");
    }

    @Test
    public void testTimestampTieBreaker() throws InterruptedException {
        KVEntry entry1 = new KVEntry("key1", "value1");
        Thread.sleep(10); // Ensure different timestamps
        KVEntry entry2 = new KVEntry("key1", "value2");

        assertTrue(entry2.isNewerThan(entry1),
                "Later entry should be newer based on timestamp");
    }

    @Test
    public void testIncrementVersion() {
        KVEntry entry = new KVEntry("key1", "value1");
        long initialTimestamp = entry.getTimestamp();

        assertEquals(1, entry.getVersion());

        entry.incrementVersion();

        assertEquals(2, entry.getVersion());
        assertTrue(entry.getTimestamp() >= initialTimestamp,
                "Timestamp should be updated");
    }
}