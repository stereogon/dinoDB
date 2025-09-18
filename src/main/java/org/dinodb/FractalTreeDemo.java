package org.dinodb;

import org.dinodb.ds.FractalTreeMap;
import org.dinodb.storage.impl.FractalTreeBasedMemtable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FractalTreeDemo {
  private static final Logger logger = LoggerFactory.getLogger(FractalTreeDemo.class);

  public static void main(String[] args) {
    System.out.println("=== FractalTreeMap Demo ===");

    // Test basic FractalTreeMap
    testFractalTreeMap();

    System.out.println("\n=== FractalTreeBasedMemtable Demo ===");

    // Test FractalTreeBasedMemtable
    testFractalTreeBasedMemtable();
  }

  private static void testFractalTreeMap() {
    FractalTreeMap<String, String> tree = new FractalTreeMap<>();

    logger.info("Testing FractalTreeMap...");

    // Add some data
    for (int i = 0; i < 20; i++) {
      tree.put("key" + i, "value" + i);
    }

    logger.info("Added 20 entries");
    logger.info("Tree size: {}", tree.size());
    logger.info("Tree height: {}", tree.getHeight());
    logger.info("Tree is valid: {}", tree.isValid());

    // Test retrieval
    for (int i = 0; i < 20; i++) {
      String key = "key" + i;
      String expectedValue = "value" + i;
      String actualValue = tree.get(key);
      if (!expectedValue.equals(actualValue)) {
        logger.error("Mismatch for key {}: expected {}, got {}", key, expectedValue, actualValue);
      }
    }
    logger.info("All retrievals successful");

    // Test deletion
    for (int i = 5; i < 15; i++) {
      String key = "key" + i;
      String removedValue = tree.remove(key);
      if (!("value" + i).equals(removedValue)) {
        logger.error(
            "Deletion mismatch for key {}: expected {}, got {}", key, "value" + i, removedValue);
      }
    }
    logger.info("Deleted 10 entries");
    logger.info("Tree size after deletion: {}", tree.size());
    logger.info("Tree height after deletion: {}", tree.getHeight());
    logger.info("Tree is valid after deletion: {}", tree.isValid());

    // Test that deleted keys are gone
    for (int i = 5; i < 15; i++) {
      String key = "key" + i;
      if (tree.get(key) != null) {
        logger.error("Key {} should have been deleted but still exists", key);
      }
    }
    logger.info("All deletions verified");
  }

  private static void testFractalTreeBasedMemtable() {
    FractalTreeBasedMemtable<String, String> memtable = new FractalTreeBasedMemtable<>(50);

    logger.info("Testing FractalTreeBasedMemtable...");

    // Add some data
    for (int i = 0; i < 30; i++) {
      memtable.put("key" + i, "value" + i);
    }

    logger.info("Added 30 entries to memtable");
    logger.info("Memtable size: {}", memtable.size());
    logger.info("Tree height: {}", memtable.getTreeHeight());
    logger.info("Tree is valid: {}", memtable.isValidTree());

    // Test retrieval
    for (int i = 0; i < 30; i++) {
      String key = "key" + i;
      String expectedValue = "value" + i;
      String actualValue = memtable.get(key);
      if (!expectedValue.equals(actualValue)) {
        logger.error(
            "Memtable mismatch for key {}: expected {}, got {}", key, expectedValue, actualValue);
      }
    }
    logger.info("All memtable retrievals successful");

    // Test tree statistics
    var stats = memtable.getTreeStats();
    logger.info("Tree statistics: {}", stats);

    // Test deletion
    for (int i = 10; i < 20; i++) {
      String key = "key" + i;
      String removedValue = memtable.remove(key);
      if (!("value" + i).equals(removedValue)) {
        logger.error(
            "Memtable deletion mismatch for key {}: expected {}, got {}",
            key,
            "value" + i,
            removedValue);
      }
    }
    logger.info("Deleted 10 entries from memtable");
    logger.info("Memtable size after deletion: {}", memtable.size());
    logger.info("Tree is valid after deletion: {}", memtable.isValidTree());

    // Test entry set
    var entries = memtable.entrySet();
    logger.info("Entry set size: {}", entries.size());
    logger.info("Expected size: {}", 30 - 10); // 30 added, 10 deleted

    // Test max size limit
    try {
      for (int i = 30; i < 100; i++) {
        memtable.put("key" + i, "value" + i);
      }
    } catch (IllegalStateException e) {
      logger.info("Max size limit reached as expected: {}", e.getMessage());
    }

    logger.info("Memtable final size: {}", memtable.size());
    logger.info("Memtable final height: {}", memtable.getTreeHeight());
    logger.info("Memtable is valid: {}", memtable.isValidTree());
  }
}
