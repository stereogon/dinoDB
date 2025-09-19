package org.dinodb.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.dinodb.storage.impl.RedBlackTreeBasedMemtable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Core LSM Tree implementation */
public class LSMTree {
  private static final Logger logger = LoggerFactory.getLogger(LSMTree.class);

  private final String dataDir;
  private final LSMConfig config;
  private final AtomicInteger sequenceNumber = new AtomicInteger(0);

  // Core components
  private RedBlackTreeBasedMemtable<String, byte[]> memtable;
  private WriteAheadLog wal;
  private final Map<String, List<SSTable>> levels = new HashMap<>();

  // Services
  private FlushTriggerService flushTriggerService;
  private CompactionService compactionService;

  public LSMTree(String dataDir, int memtableMaxSize) {
    this(dataDir, LSMConfig.builder().memtableMaxSize(memtableMaxSize).build());
  }

  public LSMTree(String dataDir, LSMConfig config) {
    this.dataDir = dataDir;
    this.config = config;

    // Initialize levels
    levels.put("L0", new ArrayList<>());
    levels.put("L1", new ArrayList<>());
    levels.put("L2", new ArrayList<>());

    initialize();
  }

  /** Initialize the LSM Tree */
  private void initialize() {
    try {
      // Create data directory
      Files.createDirectories(Paths.get(dataDir));

      // Initialize WAL
      String walPath = Paths.get(dataDir, "wal.log").toString();
      this.wal = new WriteAheadLog(walPath);

      // Initialize memtable
      this.memtable = new RedBlackTreeBasedMemtable<>(config.getMemtableMaxSize());

      // Initialize services
      this.flushTriggerService = new FlushTriggerService(config, this::flushMemtable);
      this.compactionService = new CompactionService(config, dataDir, levels, sequenceNumber);

      // Recover memtable from WAL
      recoverMemtableFromWAL();

      logger.info("LSM Tree initialized with dataDir: {}, config: {}", dataDir, config);

    } catch (IOException e) {
      logger.error("Failed to initialize LSM Tree", e);
      throw new RuntimeException("Failed to initialize LSM Tree", e);
    }
  }

  /** Put a key-value pair */
  public void put(String key, byte[] value) {
    try {
      // Create WAL entry
      WALEntry walEntry = new WALEntry(WALEntry.Operation.PUT, key, value);
      wal.append(walEntry);

      // Update memtable
      memtable.put(key, value);

      // Check if memtable needs to be flushed
      if (flushTriggerService.shouldFlushBySize(memtable.size())) {
        flushTriggerService.triggerFlush();
      }

    } catch (IOException e) {
      logger.error("Failed to put key: {}", key, e);
      throw new RuntimeException("Failed to put key", e);
    }
  }

  /** Get a value by key */
  public byte[] get(String key) {
    try {
      // First check memtable
      byte[] value = memtable.get(key);
      if (value != null) {
        return value;
      }

      // Then check SSTables in order (L0 -> L1 -> L2)
      for (String level : Arrays.asList("L0", "L1", "L2")) {
        List<SSTable> sstables = levels.get(level);
        for (SSTable sstable : sstables) {
          SSTableEntry entry = sstable.readEntry(key);
          if (entry != null) {
            if (entry.isDeleted()) {
              return null; // Key was deleted
            }
            return entry.getValue();
          }
        }
      }

      return null; // Key not found

    } catch (IOException e) {
      logger.error("Failed to get key: {}", key, e);
      throw new RuntimeException("Failed to get key", e);
    }
  }

  /** Delete a key */
  public void delete(String key) {
    try {
      // Create WAL entry for deletion
      WALEntry walEntry = new WALEntry(WALEntry.Operation.DELETE, key, null);
      wal.append(walEntry);

      // Update memtable (put null value to indicate deletion)
      memtable.put(key, null);

      // Check if memtable needs to be flushed
      if (flushTriggerService.shouldFlushBySize(memtable.size())) {
        flushTriggerService.triggerFlush();
      }

    } catch (IOException e) {
      logger.error("Failed to delete key: {}", key, e);
      throw new RuntimeException("Failed to delete key", e);
    }
  }

  /** Check if key exists */
  public boolean containsKey(String key) {
    return get(key) != null;
  }

  /** Flush memtable to SSTable */
  public void flushMemtable() {
    try {
      logger.info("Flushing memtable to SSTable");

      // Convert memtable entries to SSTable entries
      List<SSTableEntry> entries = new ArrayList<>();
      for (Map.Entry<String, byte[]> entry : memtable.entrySet()) {
        String key = entry.getKey();
        byte[] value = entry.getValue();
        boolean isDeleted = (value == null);

        SSTableEntry sstableEntry =
            new SSTableEntry(key, value, System.currentTimeMillis(), isDeleted);
        entries.add(sstableEntry);
      }

      if (entries.isEmpty()) {
        logger.info("Memtable is empty, skipping flush");
        return;
      }

      // Create SSTable
      int seqNum = sequenceNumber.incrementAndGet();
      // Avoid overwriting an existing SSTable (in case sequence wasn't initialized properly)
      Path sstDir = Paths.get(dataDir, "L0");
      Files.createDirectories(sstDir);
      Path sstablePathP = sstDir.resolve("sstable_" + seqNum + ".data");
      while (Files.exists(sstablePathP)) {
        seqNum = sequenceNumber.incrementAndGet();
        sstablePathP = sstDir.resolve("sstable_" + seqNum + ".data");
      }
      String sstablePath = sstablePathP.toString();
      String indexPath = sstDir.resolve("sstable_" + seqNum + ".index").toString();

      SSTable sstable = new SSTable(sstablePath, indexPath, "L0", seqNum);
      sstable.writeEntries(entries);

      // Add to L0 level
      levels.get("L0").add(sstable);

      // Clear memtable and WAL
      memtable.clear();
      wal.clear();

      logger.info("Successfully flushed {} entries to SSTable L0/{}", entries.size(), seqNum);

    } catch (IOException e) {
      logger.error("Failed to flush memtable", e);
      throw new RuntimeException("Failed to flush memtable", e);
    }
  }

  /** Recover memtable from WAL on startup */
  private void recoverMemtableFromWAL() {
    try {
      List<WALEntry> entries = wal.readAllEntries();
      logger.info("Recovering {} entries from WAL", entries.size());

      for (WALEntry entry : entries) {
        if (entry.getOperation() == WALEntry.Operation.PUT) {
          memtable.put(entry.getKey(), entry.getValue());
        } else if (entry.getOperation() == WALEntry.Operation.DELETE) {
          memtable.put(entry.getKey(), null); // Mark as deleted
        }
      }

      logger.info("Recovered memtable with {} entries", memtable.size());

    } catch (IOException e) {
      logger.error("Failed to recover memtable from WAL", e);
      throw new RuntimeException("Failed to recover memtable from WAL", e);
    }
  }

  /** Load existing SSTables on startup */
  public void loadExistingSSTables() {
    try {
      for (String level : Arrays.asList("L0", "L1", "L2")) {
        Path levelDir = Paths.get(dataDir, level);
        if (Files.exists(levelDir)) {
          // Track max sequence number across existing SSTables so we don't reuse IDs after restart
          final java.util.concurrent.atomic.AtomicInteger maxSeq =
              new java.util.concurrent.atomic.AtomicInteger(0);

          Files.list(levelDir)
              .filter(path -> path.toString().endsWith(".data"))
              .forEach(
                  dataFile -> {
                    try {
                      String indexFile = dataFile.toString().replace(".data", ".index");
                      int seqNum = extractSequenceNumber(dataFile.getFileName().toString());

                      SSTable sstable = new SSTable(dataFile.toString(), indexFile, level, seqNum);
                      sstable.loadIndex();
                      levels.get(level).add(sstable);

                      // update max sequence
                      if (seqNum > maxSeq.get()) {
                        maxSeq.set(seqNum);
                      }

                      logger.info("Loaded SSTable {}/{}", level, seqNum);
                    } catch (IOException e) {
                      logger.error("Failed to load SSTable: {}", dataFile, e);
                    }
                  });

          // Initialize sequenceNumber so next flush uses maxSeq + 1
          if (maxSeq.get() > sequenceNumber.get()) {
            sequenceNumber.set(maxSeq.get());
          }
        }
      }
    } catch (IOException e) {
      logger.error("Failed to load existing SSTables", e);
    }
  }

  /** Force flush memtable */
  public void forceFlush() {
    flushTriggerService.forceFlush();
  }

  /** Force compaction of a specific level */
  public void forceCompactLevel(String level) {
    if (compactionService != null) {
      compactionService.forceCompactLevel(level);
    }
  }

  /** Get statistics about the LSM Tree */
  public Map<String, Object> getStats() {
    Map<String, Object> stats = new HashMap<>();
    stats.put("memtableSize", memtable.size());
    stats.put("memtableMaxSize", config.getMemtableMaxSize());
    stats.put("walEntryCount", wal.getEntryCount());
    stats.put("walCurrentOffset", wal.getCurrentOffset());
    stats.put("timeSinceLastFlush", flushTriggerService.getTimeSinceLastFlush());

    Map<String, Integer> levelStats = new HashMap<>();
    for (Map.Entry<String, List<SSTable>> entry : levels.entrySet()) {
      levelStats.put(entry.getKey(), entry.getValue().size());
    }
    stats.put("levelSSTableCounts", levelStats);

    // Add compaction stats
    if (compactionService != null) {
      stats.put("compactionStats", compactionService.getCompactionStats());
    }

    // Add bloom filter stats
    Map<String, Object> bloomStats = new HashMap<>();
    for (String level : Arrays.asList("L0", "L1", "L2")) {
      List<SSTable> sstables = levels.get(level);
      List<Map<String, Object>> levelBloomStats = new ArrayList<>();

      for (SSTable sstable : sstables) {
        levelBloomStats.add(sstable.getBloomFilterStats());
      }

      bloomStats.put(level, levelBloomStats);
    }
    stats.put("bloomFilterStats", bloomStats);

    // Compute total entry count across memtable and all SSTables
    int totalEntries = memtable.size();
    for (List<SSTable> sstList : levels.values()) {
      for (SSTable s : sstList) {
        try {
          totalEntries += s.getEntryCount();
        } catch (Exception e) {
          logger.warn("Failed to get entry count for SSTable {}, continuing", s, e);
        }
      }
    }
    stats.put("totalEntryCount", totalEntries);

    return stats;
  }

  /** Close the LSM Tree */
  public void close() {
    try {
      // Flush memtable before closing
      if (!memtable.isEmpty()) {
        flushMemtable();
      }

      // Shutdown services
      if (flushTriggerService != null) {
        flushTriggerService.shutdown();
      }
      if (compactionService != null) {
        compactionService.shutdown();
      }

      // Close WAL
      wal.close();

      logger.info("LSM Tree closed");

    } catch (IOException e) {
      logger.error("Failed to close LSM Tree", e);
    }
  }

  /** Extract sequence number from filename */
  private int extractSequenceNumber(String filename) {
    try {
      String[] parts = filename.split("_");
      String seqPart = parts[1].split("\\.")[0];
      return Integer.parseInt(seqPart);
    } catch (Exception e) {
      logger.warn("Failed to extract sequence number from filename: {}", filename);
      return 0;
    }
  }
}
