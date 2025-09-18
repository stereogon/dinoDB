package org.dinodb.storage;

/**
 * Configuration class for LSM Tree settings
 */
public class LSMConfig {
  // Memtable settings
  private final int memtableMaxSize;
  private final long memtableMaxAgeMs; // Time-based flush trigger
  private final boolean enableTimeBasedFlush;

  // Level settings - max SSTables per level before merging
  private final int maxSSTablesL0;
  private final int maxSSTablesL1;
  private final int maxSSTablesL2;

  // Compaction settings
  private final boolean enableCompaction;
  private final long compactionIntervalMs;
  private final int maxCompactionThreads;

  // File size limits
  private final long maxSSTableSizeBytes;
  private final long maxLevelSizeBytes;

  public LSMConfig(Builder builder) {
    this.memtableMaxSize = builder.memtableMaxSize;
    this.memtableMaxAgeMs = builder.memtableMaxAgeMs;
    this.enableTimeBasedFlush = builder.enableTimeBasedFlush;
    this.maxSSTablesL0 = builder.maxSSTablesL0;
    this.maxSSTablesL1 = builder.maxSSTablesL1;
    this.maxSSTablesL2 = builder.maxSSTablesL2;
    this.enableCompaction = builder.enableCompaction;
    this.compactionIntervalMs = builder.compactionIntervalMs;
    this.maxCompactionThreads = builder.maxCompactionThreads;
    this.maxSSTableSizeBytes = builder.maxSSTableSizeBytes;
    this.maxLevelSizeBytes = builder.maxLevelSizeBytes;
  }

  // Getters
  public int getMemtableMaxSize() {
    return memtableMaxSize;
  }

  public long getMemtableMaxAgeMs() {
    return memtableMaxAgeMs;
  }

  public boolean isEnableTimeBasedFlush() {
    return enableTimeBasedFlush;
  }

  public int getMaxSSTablesL0() {
    return maxSSTablesL0;
  }

  public int getMaxSSTablesL1() {
    return maxSSTablesL1;
  }

  public int getMaxSSTablesL2() {
    return maxSSTablesL2;
  }

  public boolean isEnableCompaction() {
    return enableCompaction;
  }

  public long getCompactionIntervalMs() {
    return compactionIntervalMs;
  }

  public int getMaxCompactionThreads() {
    return maxCompactionThreads;
  }

  public long getMaxSSTableSizeBytes() {
    return maxSSTableSizeBytes;
  }

  public long getMaxLevelSizeBytes() {
    return maxLevelSizeBytes;
  }

  public int getMaxSSTablesForLevel(String level) {
    switch (level) {
      case "L0":
        return maxSSTablesL0;
      case "L1":
        return maxSSTablesL1;
      case "L2":
        return maxSSTablesL2;
      default:
        return Integer.MAX_VALUE;
    }
  }

  public static class Builder {
    // Default values
    private int memtableMaxSize = 1000;
    private long memtableMaxAgeMs = 300000; // 5 minutes
    private boolean enableTimeBasedFlush = true;
    private int maxSSTablesL0 = 4;
    private int maxSSTablesL1 = 10;
    private int maxSSTablesL2 = 20;
    private boolean enableCompaction = true;
    private long compactionIntervalMs = 60000; // 1 minute
    private int maxCompactionThreads = 2;
    private long maxSSTableSizeBytes = 64 * 1024 * 1024; // 64MB
    private long maxLevelSizeBytes = 256 * 1024 * 1024; // 256MB

    public Builder memtableMaxSize(int size) {
      this.memtableMaxSize = size;
      return this;
    }

    public Builder memtableMaxAgeMs(long ageMs) {
      this.memtableMaxAgeMs = ageMs;
      return this;
    }

    public Builder enableTimeBasedFlush(boolean enable) {
      this.enableTimeBasedFlush = enable;
      return this;
    }

    public Builder maxSSTablesL0(int max) {
      this.maxSSTablesL0 = max;
      return this;
    }

    public Builder maxSSTablesL1(int max) {
      this.maxSSTablesL1 = max;
      return this;
    }

    public Builder maxSSTablesL2(int max) {
      this.maxSSTablesL2 = max;
      return this;
    }

    public Builder enableCompaction(boolean enable) {
      this.enableCompaction = enable;
      return this;
    }

    public Builder compactionIntervalMs(long intervalMs) {
      this.compactionIntervalMs = intervalMs;
      return this;
    }

    public Builder maxCompactionThreads(int threads) {
      this.maxCompactionThreads = threads;
      return this;
    }

    public Builder maxSSTableSizeBytes(long sizeBytes) {
      this.maxSSTableSizeBytes = sizeBytes;
      return this;
    }

    public Builder maxLevelSizeBytes(long sizeBytes) {
      this.maxLevelSizeBytes = sizeBytes;
      return this;
    }

    public LSMConfig build() {
      return new LSMConfig(this);
    }
  }

  public static Builder builder() {
    return new Builder();
  }
}
