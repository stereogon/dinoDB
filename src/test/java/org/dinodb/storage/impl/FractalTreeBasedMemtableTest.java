package org.dinodb.storage.impl;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@Disabled("FractalTreeBasedMemtable tests disabled: using RedBlackTree memtable instead")
public class FractalTreeBasedMemtableTest {
  private FractalTreeBasedMemtable<String, String> memtable;

  @BeforeEach
  void setUp() {
    memtable = new FractalTreeBasedMemtable<>(100);
  }

  @Test
  void testBasicOperations() {
    // Test put and get
    memtable.put("key1", "value1");
    memtable.put("key2", "value2");
    memtable.put("key3", "value3");

    assertEquals("value1", memtable.get("key1"));
    assertEquals("value2", memtable.get("key2"));
    assertEquals("value3", memtable.get("key3"));
    assertEquals(3, memtable.size());
  }

  @Test
  void testContainsKey() {
    memtable.put("key1", "value1");

    assertTrue(memtable.containsKey("key1"));
    assertFalse(memtable.containsKey("nonexistent"));
  }

  @Test
  void testRemove() {
    memtable.put("key1", "value1");
    memtable.put("key2", "value2");
    memtable.put("key3", "value3");

    assertEquals("value2", memtable.remove("key2"));
    assertNull(memtable.get("key2"));
    assertFalse(memtable.containsKey("key2"));
    assertEquals(2, memtable.size());
  }

  @Test
  void testClear() {
    memtable.put("key1", "value1");
    memtable.put("key2", "value2");

    memtable.clear();
    assertTrue(memtable.isEmpty());
    assertEquals(0, memtable.size());
    assertNull(memtable.get("key1"));
  }

  @Test
  void testEntrySet() {
    memtable.put("key1", "value1");
    memtable.put("key2", "value2");
    memtable.put("key3", "value3");

    Set<Map.Entry<String, String>> entries = memtable.entrySet();
    assertEquals(3, entries.size());

    assertTrue(
        entries.stream().anyMatch(e -> e.getKey().equals("key1") && e.getValue().equals("value1")));
    assertTrue(
        entries.stream().anyMatch(e -> e.getKey().equals("key2") && e.getValue().equals("value2")));
    assertTrue(
        entries.stream().anyMatch(e -> e.getKey().equals("key3") && e.getValue().equals("value3")));
  }

  @Test
  void testMaxSizeLimit() {
    // Fill memtable to capacity
    for (int i = 0; i < 100; i++) {
      memtable.put("key" + i, "value" + i);
    }

    assertEquals(100, memtable.size());

    // Try to add one more - should throw exception
    assertThrows(
        IllegalStateException.class,
        () -> {
          memtable.put("key100", "value100");
        });
  }

  @Test
  void testTreeHeight() {
    // Empty memtable should have height 0
    assertEquals(0, memtable.getTreeHeight());

    // Add some keys and check height
    memtable.put("key1", "value1");
    assertTrue(memtable.getTreeHeight() > 0);

    // Add more keys to potentially increase height
    for (int i = 2; i <= 20; i++) {
      memtable.put("key" + i, "value" + i);
    }

    assertTrue(memtable.getTreeHeight() > 0);
    assertTrue(memtable.isValidTree());
  }

  @Test
  void testTreeValidity() {
    // Add many keys
    for (int i = 0; i < 50; i++) {
      memtable.put("key" + i, "value" + i);
    }

    // Verify tree is valid
    assertTrue(memtable.isValidTree());

    // Delete some keys
    for (int i = 10; i < 20; i++) {
      memtable.remove("key" + i);
    }

    // Verify tree is still valid after deletion
    assertTrue(memtable.isValidTree());
  }

  @Test
  void testTreeStats() {
    memtable.put("key1", "value1");
    memtable.put("key2", "value2");

    Map<String, Object> stats = memtable.getTreeStats();

    assertEquals(2, stats.get("size"));
    assertTrue((Integer) stats.get("height") > 0);
    assertTrue((Boolean) stats.get("isValid"));
    assertFalse((Boolean) stats.get("isEmpty"));
  }

  @Test
  void testConcurrentAccess() throws InterruptedException {
    // Test that the memtable handles concurrent access properly
    Thread[] threads = new Thread[10];

    for (int i = 0; i < 10; i++) {
      final int threadId = i;
      threads[i] =
          new Thread(
              () -> {
                for (int j = 0; j < 10; j++) {
                  String key = "key" + threadId + "_" + j;
                  String value = "value" + threadId + "_" + j;
                  memtable.put(key, value);
                }
              });
    }

    // Start all threads
    for (Thread thread : threads) {
      thread.start();
    }

    // Wait for all threads to complete
    for (Thread thread : threads) {
      thread.join();
    }

    // Verify all keys are present
    for (int i = 0; i < 10; i++) {
      for (int j = 0; j < 10; j++) {
        String key = "key" + i + "_" + j;
        String expectedValue = "value" + i + "_" + j;
        assertEquals(expectedValue, memtable.get(key));
      }
    }

    // Verify tree is still valid
    assertTrue(memtable.isValidTree());
    assertEquals(100, memtable.size());
  }
}
