package org.dinodb.storage;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Service responsible for SSTable compaction and merging */
public class CompactionService {
  private static final Logger logger = LoggerFactory.getLogger(CompactionService.class);

  private final LSMConfig config;
  private final String dataDir;
  private final Map<String, List<SSTable>> levels;
  private final ReadWriteLock lock = new ReentrantReadWriteLock();
  private final ScheduledExecutorService scheduler;
  private final AtomicInteger sequenceNumber;

  public CompactionService(
      LSMConfig config,
      String dataDir,
      Map<String, List<SSTable>> levels,
      AtomicInteger sequenceNumber) {
    this.config = config;
    this.dataDir = dataDir;
    this.levels = levels;
    this.sequenceNumber = sequenceNumber;
    this.scheduler = Executors.newScheduledThreadPool(config.getMaxCompactionThreads());

    if (config.isEnableCompaction()) {
      startCompactionScheduler();
    }
  }

  /** Start the compaction scheduler */
  private void startCompactionScheduler() {
    scheduler.scheduleWithFixedDelay(
        this::checkAndTriggerCompaction,
        config.getCompactionIntervalMs(),
        config.getCompactionIntervalMs(),
        TimeUnit.MILLISECONDS);
    logger.info(
        "Compaction scheduler started with interval: {}ms", config.getCompactionIntervalMs());
  }

  /** Check if compaction is needed and trigger it */
  public void checkAndTriggerCompaction() {
    lock.writeLock().lock();
    try {
      // Check each level for compaction needs
      for (String level : Arrays.asList("L0", "L1", "L2")) {
        if (shouldCompactLevel(level)) {
          logger.info("Triggering compaction for level: {}", level);
          compactLevel(level);
        }
      }
    } finally {
      lock.writeLock().unlock();
    }
  }

  /** Check if a level needs compaction */
  private boolean shouldCompactLevel(String level) {
    List<SSTable> sstables = levels.get(level);
    if (sstables == null || sstables.isEmpty()) {
      return false;
    }

    // Check SSTable count limit
    int maxSSTables = config.getMaxSSTablesForLevel(level);
    if (sstables.size() >= maxSSTables) {
      logger.debug("Level {} has {} SSTables, limit is {}", level, sstables.size(), maxSSTables);
      return true;
    }

    // Check total size limit
    long totalSize = 0;
    for (SSTable sstable : sstables) {
      try {
        totalSize += sstable.getFileSize();
      } catch (IOException e) {
        logger.warn("Failed to get size for SSTable in level {}", level, e);
      }
    }

    if (totalSize >= config.getMaxLevelSizeBytes()) {
      logger.debug(
          "Level {} total size {} bytes exceeds limit {} bytes",
          level,
          totalSize,
          config.getMaxLevelSizeBytes());
      return true;
    }

    return false;
  }

  /** Compact a specific level */
  private void compactLevel(String level) {
    try {
      List<SSTable> sstables = levels.get(level);
      if (sstables.isEmpty()) {
        return;
      }

      // Determine target level
      String targetLevel = getTargetLevel(level);

      // Select SSTables to compact
      List<SSTable> sstablesToCompact = selectSSTablesForCompaction(sstables, level);
      if (sstablesToCompact.isEmpty()) {
        return;
      }

      logger.info(
          "Compacting {} SSTables from {} to {}", sstablesToCompact.size(), level, targetLevel);

      // Merge SSTables
      SSTable mergedSSTable = mergeSSTables(sstablesToCompact, targetLevel);

      // Update level lists
      levels.get(level).removeAll(sstablesToCompact);
      levels.get(targetLevel).add(mergedSSTable);

      // Delete old SSTables
      for (SSTable sstable : sstablesToCompact) {
        sstable.delete();
      }

      logger.info(
          "Successfully compacted {} SSTables from {} to {}",
          sstablesToCompact.size(),
          level,
          targetLevel);

    } catch (Exception e) {
      logger.error("Failed to compact level: {}", level, e);
    }
  }

  /** Get the target level for compaction */
  private String getTargetLevel(String currentLevel) {
    switch (currentLevel) {
      case "L0":
        return "L1";
      case "L1":
        return "L2";
      case "L2":
        return "L2"; // L2 is the final level
      default:
        return currentLevel;
    }
  }

  /** Select SSTables for compaction */
  private List<SSTable> selectSSTablesForCompaction(List<SSTable> sstables, String level) {
    // For now, select all SSTables in the level
    // In a more sophisticated implementation, we could select based on:
    // - Key range overlap
    // - File size
    // - Age
    // - Read frequency

    int maxToCompact = Math.min(sstables.size(), config.getMaxSSTablesForLevel(level));
    return new ArrayList<>(sstables.subList(0, maxToCompact));
  }

  /** Merge multiple SSTables into one */
  private SSTable mergeSSTables(List<SSTable> sstables, String targetLevel) throws IOException {
    // Collect all entries from all SSTables
    List<SSTableEntry> allEntries = new ArrayList<>();
    Map<String, SSTableEntry> keyToEntry = new HashMap<>();

    // Merge bloom filters
    BloomFilter mergedBloomFilter = null;
    int totalExpectedElements = 0;

    for (SSTable sstable : sstables) {
      List<SSTableEntry> entries = sstable.readAllEntries();
      totalExpectedElements += entries.size();

      for (SSTableEntry entry : entries) {
        String key = entry.getKey();

        // Keep the latest version of each key (based on timestamp)
        SSTableEntry existingEntry = keyToEntry.get(key);
        if (existingEntry == null || entry.getTimestamp() > existingEntry.getTimestamp()) {
          keyToEntry.put(key, entry);
        }
      }

      // Merge bloom filters
      Map<String, Object> bloomStats = sstable.getBloomFilterStats();
      if ((Boolean) bloomStats.get("present")) {
        if (mergedBloomFilter == null) {
          // Create new bloom filter for merged data
          mergedBloomFilter = new BloomFilter(totalExpectedElements, 0.01);
        }
        // Note: We can't directly merge bloom filters from different SSTables
        // because they might have different bit set sizes. Instead, we'll
        // rebuild the bloom filter from the merged entries.
      }
    }

    // Convert to list and sort by key
    allEntries.addAll(keyToEntry.values());
    allEntries.sort(Comparator.comparing(SSTableEntry::getKey));

    // Create new SSTable
    int seqNum = sequenceNumber.incrementAndGet();
    String sstablePath = Paths.get(dataDir, targetLevel, "sstable_" + seqNum + ".data").toString();
    String indexPath = Paths.get(dataDir, targetLevel, "sstable_" + seqNum + ".index").toString();

    SSTable mergedSSTable = new SSTable(sstablePath, indexPath, targetLevel, seqNum);
    mergedSSTable.writeEntries(allEntries);

    logger.info(
        "Created merged SSTable {}/{} with {} entries and bloom filter",
        targetLevel,
        seqNum,
        allEntries.size());

    return mergedSSTable;
  }

  /** Force compaction of a specific level */
  public void forceCompactLevel(String level) {
    lock.writeLock().lock();
    try {
      compactLevel(level);
    } finally {
      lock.writeLock().unlock();
    }
  }

  /** Get compaction statistics */
  public Map<String, Object> getCompactionStats() {
    lock.readLock().lock();
    try {
      Map<String, Object> stats = new HashMap<>();

      for (String level : Arrays.asList("L0", "L1", "L2")) {
        List<SSTable> sstables = levels.get(level);
        Map<String, Object> levelStats = new HashMap<>();
        levelStats.put("sstableCount", sstables.size());
        levelStats.put("maxAllowed", config.getMaxSSTablesForLevel(level));

        long totalSize = 0;
        for (SSTable sstable : sstables) {
          try {
            totalSize += sstable.getFileSize();
          } catch (IOException e) {
            // Ignore
          }
        }
        levelStats.put("totalSizeBytes", totalSize);
        levelStats.put("maxSizeBytes", config.getMaxLevelSizeBytes());

        stats.put(level, levelStats);
      }

      return stats;
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Shutdown the compaction service */
  public void shutdown() {
    scheduler.shutdown();
    try {
      if (!scheduler.awaitTermination(30, TimeUnit.SECONDS)) {
        scheduler.shutdownNow();
      }
    } catch (InterruptedException e) {
      scheduler.shutdownNow();
      Thread.currentThread().interrupt();
    }
    logger.info("Compaction service shutdown");
  }
}
