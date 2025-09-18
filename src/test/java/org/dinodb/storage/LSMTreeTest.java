package org.dinodb.storage;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class LSMTreeTest {
  private LSMTree lsmTree;
  private String testDataDir = "test_data";

  @BeforeEach
  void setUp() throws IOException {
    // Clean up test directory
    if (Files.exists(Paths.get(testDataDir))) {
      Files.walk(Paths.get(testDataDir))
          .sorted((a, b) -> b.compareTo(a))
          .forEach(
              path -> {
                try {
                  Files.delete(path);
                } catch (IOException e) {
                  // Ignore
                }
              });
    }

    lsmTree = new LSMTree(testDataDir, 10); // Small memtable for testing
  }

  @AfterEach
  void tearDown() {
    if (lsmTree != null) {
      lsmTree.close();
    }
  }

  @Test
  void testBasicOperations() {
    // Test put and get
    lsmTree.put("key1", "value1".getBytes());
    lsmTree.put("key2", "value2".getBytes());

    byte[] value1 = lsmTree.get("key1");
    byte[] value2 = lsmTree.get("key2");

    assertNotNull(value1);
    assertNotNull(value2);
    assertEquals("value1", new String(value1));
    assertEquals("value2", new String(value2));
  }

  @Test
  void testContainsKey() {
    lsmTree.put("key1", "value1".getBytes());

    assertTrue(lsmTree.containsKey("key1"));
    assertFalse(lsmTree.containsKey("nonexistent"));
  }

  @Test
  void testDelete() {
    lsmTree.put("key1", "value1".getBytes());
    assertTrue(lsmTree.containsKey("key1"));

    lsmTree.delete("key1");
    assertFalse(lsmTree.containsKey("key1"));
    assertNull(lsmTree.get("key1"));
  }

  @Test
  void testMemtableFlush() {
    // Fill memtable beyond capacity to trigger flush
    for (int i = 0; i < 15; i++) {
      lsmTree.put("key" + i, ("value" + i).getBytes());
    }

    // All keys should still be accessible
    for (int i = 0; i < 15; i++) {
      assertTrue(lsmTree.containsKey("key" + i));
      assertEquals("value" + i, new String(lsmTree.get("key" + i)));
    }
  }

  @Test
  void testRecovery() {
    // Put some data
    lsmTree.put("key1", "value1".getBytes());
    lsmTree.put("key2", "value2".getBytes());

    // Close and recreate LSM Tree
    lsmTree.close();
    lsmTree = new LSMTree(testDataDir, 10);
    lsmTree.loadExistingSSTables();

    // Data should be recovered
    assertEquals("value1", new String(lsmTree.get("key1")));
    assertEquals("value2", new String(lsmTree.get("key2")));
  }

  @Test
  void testStats() {
    lsmTree.put("key1", "value1".getBytes());
    lsmTree.put("key2", "value2".getBytes());

    var stats = lsmTree.getStats();
    assertNotNull(stats);
    assertTrue((Integer) stats.get("memtableSize") >= 2);
    assertTrue((Integer) stats.get("walEntryCount") >= 2);
  }
}
