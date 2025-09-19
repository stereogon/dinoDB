package org.dinodb.storage;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SSTable (Sorted String Table) implementation with index */
public class SSTable {
  private static final Logger logger = LoggerFactory.getLogger(SSTable.class);

  private final Path dataFile;
  private final Path indexFile;
  private final Map<String, IndexEntry> index = new ConcurrentHashMap<>();
  private final ReadWriteLock lock = new ReentrantReadWriteLock();
  private final String level;
  private final int sequenceNumber;
  private BloomFilter bloomFilter;

  public SSTable(String dataFilePath, String indexFilePath, String level, int sequenceNumber) {
    this.dataFile = Paths.get(dataFilePath);
    this.indexFile = Paths.get(indexFilePath);
    this.level = level;
    this.sequenceNumber = sequenceNumber;
  }

  /** Write entries to SSTable and build index */
  public void writeEntries(List<SSTableEntry> entries) throws IOException {
    lock.writeLock().lock();
    try {
      // Sort entries by key for SSTable format
      entries.sort(Comparator.comparing(SSTableEntry::getKey));

      // Create bloom filter
      this.bloomFilter = new BloomFilter(entries.size(), 0.01); // 1% false positive rate

      // Create directory if it doesn't exist
      Files.createDirectories(dataFile.getParent());
      Files.createDirectories(indexFile.getParent());

      // Write data file
      try (FileOutputStream dataFos = new FileOutputStream(dataFile.toFile());
          FileOutputStream indexFos = new FileOutputStream(indexFile.toFile())) {

        long currentOffset = 0;

        for (SSTableEntry entry : entries) {
          byte[] serialized = entry.serialize();

          // Remember offset for this entry (point to the size field start)
          long entryOffset = currentOffset;

          // Write entry size (4 bytes)
          ByteBuffer sizeBuffer = ByteBuffer.allocate(4);
          sizeBuffer.putInt(serialized.length);
          sizeBuffer.flip();
          dataFos.write(sizeBuffer.array());
          currentOffset += 4;

          // Write entry data
          dataFos.write(serialized);

          // Add to bloom filter
          bloomFilter.add(entry.getKey());

          // Create index entry pointing to the start of the entry (size field)
          IndexEntry indexEntry = new IndexEntry(entry.getKey(), entryOffset, serialized.length);
          index.put(entry.getKey(), indexEntry);

          // Write index entry
          writeIndexEntry(indexFos, indexEntry);
          logger.info("Wrote index entry: {}", indexEntry);

          currentOffset += serialized.length;
        }

        dataFos.flush();
        indexFos.flush();
      }

      // Save bloom filter
      saveBloomFilter();

      logger.info(
          "Written {} entries to SSTable {}/{} with bloom filter",
          entries.size(),
          level,
          sequenceNumber);

    } finally {
      lock.writeLock().unlock();
    }
  }

  /** Read an entry by key using index */
  public SSTableEntry readEntry(String key) throws IOException {
    lock.readLock().lock();
    try {
      // First check bloom filter for fast rejection
      if (bloomFilter != null && !bloomFilter.mightContain(key)) {
        return null; // Definitely not present
      }

      IndexEntry indexEntry = index.get(key);
      if (indexEntry == null) {
        return null;
      }

      try (RandomAccessFile raf = new RandomAccessFile(dataFile.toFile(), "r")) {
        // Seek to the entry position
        raf.seek(indexEntry.getOffset());

        // Read entry size (4 bytes)
        int entrySize = raf.readInt();

        // Sanity checks and logging
        logger.debug(
            "Reading SSTable entry for key='{}' at offset={} size={} dataFileSize={}",
            key,
            indexEntry.getOffset(),
            entrySize,
            Files.size(dataFile));

        // Read the entry bytes fully
        byte[] entryData = new byte[entrySize];
        try {
          raf.readFully(entryData);
        } catch (EOFException eof) {
          throw new IOException("Failed to read complete entry data (EOF)", eof);
        }

        return SSTableEntry.deserialize(entryData);
      }

    } finally {
      lock.readLock().unlock();
    }
  }

  /** Read all entries from SSTable */
  public List<SSTableEntry> readAllEntries() throws IOException {
    lock.readLock().lock();
    try {
      List<SSTableEntry> entries = new ArrayList<>();

      if (!Files.exists(dataFile) || Files.size(dataFile) == 0) {
        return entries;
      }

      try (FileInputStream fis = new FileInputStream(dataFile.toFile())) {
        long position = 0;
        long fileSize = Files.size(dataFile);

        while (position < fileSize) {
          // Read entry size
          byte[] sizeBytes = new byte[4];
          int bytesRead = fis.read(sizeBytes);
          if (bytesRead != 4) {
            break;
          }

          ByteBuffer sizeBuffer = ByteBuffer.wrap(sizeBytes);
          int entrySize = sizeBuffer.getInt();
          position += 4;

          // Read entry data
          byte[] entryData = new byte[entrySize];
          bytesRead = fis.read(entryData);
          if (bytesRead != entrySize) {
            logger.warn(
                "Incomplete entry at position {}, expected {} bytes, got {}",
                position,
                entrySize,
                bytesRead);
            break;
          }

          SSTableEntry entry = SSTableEntry.deserialize(entryData);
          entries.add(entry);

          position += entrySize;
        }
      }

      logger.debug("Read {} entries from SSTable {}/{}", entries.size(), level, sequenceNumber);
      return entries;

    } finally {
      lock.readLock().unlock();
    }
  }

  /** Load index from disk */
  public void loadIndex() throws IOException {
    lock.writeLock().lock();
    try {
      if (!Files.exists(indexFile)) {
        logger.warn("Index file does not exist: {}", indexFile);
        return;
      }

      try (FileInputStream fis = new FileInputStream(indexFile.toFile())) {
        long position = 0;
        long fileSize = Files.size(indexFile);

        while (position < fileSize) {
          IndexEntry entry = readIndexEntry(fis);
          if (entry != null) {
            index.put(entry.getKey(), entry);
            position += calculateIndexEntrySize(entry);
          } else {
            break;
          }
        }
      }

      // Load bloom filter if it exists
      loadBloomFilter();

      logger.info("Loaded {} index entries for SSTable {}/{}", index.size(), level, sequenceNumber);

    } finally {
      lock.writeLock().unlock();
    }
  }

  /** Get all keys in this SSTable */
  public Set<String> getKeys() {
    lock.readLock().lock();
    try {
      return new HashSet<>(index.keySet());
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Check if this SSTable contains a key */
  public boolean containsKey(String key) {
    lock.readLock().lock();
    try {
      return index.containsKey(key);
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Get the number of entries in this SSTable */
  public int getEntryCount() {
    lock.readLock().lock();
    try {
      return index.size();
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Get file size */
  public long getFileSize() throws IOException {
    lock.readLock().lock();
    try {
      return Files.exists(dataFile) ? Files.size(dataFile) : 0;
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Delete the SSTable files */
  public void delete() throws IOException {
    lock.writeLock().lock();
    try {
      if (Files.exists(dataFile)) {
        Files.delete(dataFile);
      }
      if (Files.exists(indexFile)) {
        Files.delete(indexFile);
      }
      index.clear();
      logger.info("Deleted SSTable {}/{}", level, sequenceNumber);
    } finally {
      lock.writeLock().unlock();
    }
  }

  // Getters
  public String getLevel() {
    return level;
  }

  public int getSequenceNumber() {
    return sequenceNumber;
  }

  public Path getDataFile() {
    return dataFile;
  }

  public Path getIndexFile() {
    return indexFile;
  }

  private void writeIndexEntry(FileOutputStream fos, IndexEntry entry) throws IOException {
    ByteBuffer buffer = ByteBuffer.allocate(calculateIndexEntrySize(entry));

    // Write key length and key
    byte[] keyBytes = entry.getKey().getBytes();
    buffer.putInt(keyBytes.length);
    buffer.put(keyBytes);

    // Write offset
    buffer.putLong(entry.getOffset());

    // Write size
    buffer.putInt(entry.getSize());

    fos.write(buffer.array());
  }

  private IndexEntry readIndexEntry(FileInputStream fis) throws IOException {
    // Read key length
    byte[] keyLengthBytes = new byte[4];
    int bytesRead = fis.read(keyLengthBytes);
    if (bytesRead != 4) {
      return null;
    }

    ByteBuffer keyLengthBuffer = ByteBuffer.wrap(keyLengthBytes);
    int keyLength = keyLengthBuffer.getInt();

    // Read key
    byte[] keyBytes = new byte[keyLength];
    bytesRead = fis.read(keyBytes);
    if (bytesRead != keyLength) {
      return null;
    }
    String key = new String(keyBytes);

    // Read offset
    byte[] offsetBytes = new byte[8];
    bytesRead = fis.read(offsetBytes);
    if (bytesRead != 8) {
      return null;
    }

    ByteBuffer offsetBuffer = ByteBuffer.wrap(offsetBytes);
    long offset = offsetBuffer.getLong();

    // Read size
    byte[] sizeBytes = new byte[4];
    bytesRead = fis.read(sizeBytes);
    if (bytesRead != 4) {
      return null;
    }

    ByteBuffer sizeBuffer = ByteBuffer.wrap(sizeBytes);
    int size = sizeBuffer.getInt();

    return new IndexEntry(key, offset, size);
  }

  private int calculateIndexEntrySize(IndexEntry entry) {
    return 4 + entry.getKey().getBytes().length + 8 + 4; // keyLength + key + offset + size
  }

  /** Save bloom filter to disk */
  private void saveBloomFilter() throws IOException {
    if (bloomFilter == null) {
      return;
    }

    String bloomFilterPath = dataFile.toString().replace(".data", ".bloom");
    try (FileOutputStream fos = new FileOutputStream(bloomFilterPath)) {
      byte[] bloomData = bloomFilter.serialize();
      fos.write(bloomData);
      fos.flush();
    }

    logger.debug("Saved bloom filter for SSTable {}/{}", level, sequenceNumber);
  }

  /** Load bloom filter from disk */
  private void loadBloomFilter() throws IOException {
    String bloomFilterPath = dataFile.toString().replace(".data", ".bloom");
    Path bloomFile = Paths.get(bloomFilterPath);

    if (!Files.exists(bloomFile)) {
      logger.debug("Bloom filter file does not exist: {}", bloomFile);
      return;
    }

    try (FileInputStream fis = new FileInputStream(bloomFile.toFile())) {
      byte[] bloomData = new byte[(int) Files.size(bloomFile)];
      int bytesRead = fis.read(bloomData);
      if (bytesRead == bloomData.length) {
        this.bloomFilter = BloomFilter.deserialize(bloomData);
        logger.debug("Loaded bloom filter for SSTable {}/{}", level, sequenceNumber);
      }
    }
  }

  /** Get bloom filter statistics */
  public Map<String, Object> getBloomFilterStats() {
    if (bloomFilter == null) {
      return Map.of("present", false);
    }

    Map<String, Object> stats = new HashMap<>();
    stats.put("present", true);
    stats.put("bitSetSize", bloomFilter.getBitSetSize());
    stats.put("hashFunctions", bloomFilter.getNumberOfHashFunctions());
    stats.put("actualElements", bloomFilter.getActualNumberOfElements());
    stats.put("expectedElements", bloomFilter.getExpectedNumberOfElements());
    stats.put("falsePositiveRate", bloomFilter.getCurrentFalsePositiveRate());
    stats.put("bitCount", bloomFilter.getBitCount());

    return stats;
  }
}
