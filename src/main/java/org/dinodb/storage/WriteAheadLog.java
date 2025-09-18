package org.dinodb.storage;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Write-Ahead Log implementation for durability */
public class WriteAheadLog {
  private static final Logger logger = LoggerFactory.getLogger(WriteAheadLog.class);

  private final Path walFile;
  private final ReadWriteLock lock = new ReentrantReadWriteLock();
  private final FileOutputStream fos;
  private final FileChannel channel;
  private long currentOffset = 0;
  private final List<Long> entryOffsets = new ArrayList<>();

  public WriteAheadLog(String walFilePath) throws IOException {
    this.walFile = Paths.get(walFilePath);

    // Create directory if it doesn't exist
    Files.createDirectories(walFile.getParent());

    // Open file for writing
    this.fos = new FileOutputStream(walFile.toFile(), true);
    this.channel = fos.getChannel();

    // If file exists, read existing entries to build offset list
    if (Files.exists(walFile) && Files.size(walFile) > 0) {
      loadExistingEntries();
    }

    logger.info("WAL initialized at: {}, current offset: {}", walFile, currentOffset);
  }

  /** Append an entry to the WAL */
  public long append(WALEntry entry) throws IOException {
    lock.writeLock().lock();
    try {
      byte[] serialized = entry.serialize();

      // Write entry size first (4 bytes)
      ByteBuffer sizeBuffer = ByteBuffer.allocate(4);
      sizeBuffer.putInt(serialized.length);
      sizeBuffer.flip();
      channel.write(sizeBuffer);

      // Write the actual entry
      ByteBuffer entryBuffer = ByteBuffer.wrap(serialized);
      channel.write(entryBuffer);

      // Force write to disk
      channel.force(false);

      // Record offset for this entry
      long entryOffset = currentOffset;
      entryOffsets.add(entryOffset);
      currentOffset += 4 + serialized.length; // size + entry

      logger.debug("Appended WAL entry at offset {}: {}", entryOffset, entry);
      return entryOffset;

    } finally {
      lock.writeLock().unlock();
    }
  }

  /** Read all entries from the WAL */
  public List<WALEntry> readAllEntries() throws IOException {
    lock.readLock().lock();
    try {
      List<WALEntry> entries = new ArrayList<>();

      if (!Files.exists(walFile) || Files.size(walFile) == 0) {
        return entries;
      }

      try (FileInputStream fis = new FileInputStream(walFile.toFile());
          FileChannel readChannel = fis.getChannel()) {

        long position = 0;
        long fileSize = readChannel.size();

        while (position < fileSize) {
          // Read entry size
          ByteBuffer sizeBuffer = ByteBuffer.allocate(4);
          int bytesRead = readChannel.read(sizeBuffer, position);
          if (bytesRead != 4) {
            break;
          }
          sizeBuffer.flip();
          int entrySize = sizeBuffer.getInt();
          position += 4;

          // Read entry data
          ByteBuffer entryBuffer = ByteBuffer.allocate(entrySize);
          bytesRead = readChannel.read(entryBuffer, position);
          if (bytesRead != entrySize) {
            logger.warn(
                "Incomplete entry at position {}, expected {} bytes, got {}",
                position,
                entrySize,
                bytesRead);
            break;
          }
          entryBuffer.flip();

          // Deserialize entry
          byte[] entryData = new byte[entrySize];
          entryBuffer.get(entryData);
          WALEntry entry = WALEntry.deserialize(entryData);

          if (entry.isValid()) {
            entries.add(entry);
          } else {
            logger.warn("Invalid WAL entry at position {}, checksum mismatch", position);
          }

          position += entrySize;
        }
      }

      logger.info("Read {} entries from WAL", entries.size());
      return entries;

    } finally {
      lock.readLock().unlock();
    }
  }

  /** Read entries from a specific offset */
  public List<WALEntry> readEntriesFromOffset(long offset) throws IOException {
    lock.readLock().lock();
    try {
      List<WALEntry> entries = new ArrayList<>();

      if (!Files.exists(walFile) || Files.size(walFile) <= offset) {
        return entries;
      }

      try (FileInputStream fis = new FileInputStream(walFile.toFile());
          FileChannel readChannel = fis.getChannel()) {

        long position = offset;
        long fileSize = readChannel.size();

        while (position < fileSize) {
          // Read entry size
          ByteBuffer sizeBuffer = ByteBuffer.allocate(4);
          int bytesRead = readChannel.read(sizeBuffer, position);
          if (bytesRead != 4) {
            break;
          }
          sizeBuffer.flip();
          int entrySize = sizeBuffer.getInt();
          position += 4;

          // Read entry data
          ByteBuffer entryBuffer = ByteBuffer.allocate(entrySize);
          bytesRead = readChannel.read(entryBuffer, position);
          if (bytesRead != entrySize) {
            logger.warn(
                "Incomplete entry at position {}, expected {} bytes, got {}",
                position,
                entrySize,
                bytesRead);
            break;
          }
          entryBuffer.flip();

          // Deserialize entry
          byte[] entryData = new byte[entrySize];
          entryBuffer.get(entryData);
          WALEntry entry = WALEntry.deserialize(entryData);

          if (entry.isValid()) {
            entries.add(entry);
          } else {
            logger.warn("Invalid WAL entry at position {}, checksum mismatch", position);
          }

          position += entrySize;
        }
      }

      logger.debug("Read {} entries from WAL starting at offset {}", entries.size(), offset);
      return entries;

    } finally {
      lock.readLock().unlock();
    }
  }

  /** Get the current offset (for tracking purposes) */
  public long getCurrentOffset() {
    lock.readLock().lock();
    try {
      return currentOffset;
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Get the number of entries in the WAL */
  public int getEntryCount() {
    lock.readLock().lock();
    try {
      return entryOffsets.size();
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Clear the WAL (used after successful flush to SSTable) */
  public void clear() throws IOException {
    lock.writeLock().lock();
    try {
      channel.truncate(0);
      currentOffset = 0;
      entryOffsets.clear();
      logger.info("WAL cleared");
    } finally {
      lock.writeLock().unlock();
    }
  }

  /** Close the WAL */
  public void close() throws IOException {
    lock.writeLock().lock();
    try {
      if (channel != null) {
        channel.close();
      }
      if (fos != null) {
        fos.close();
      }
      logger.info("WAL closed");
    } finally {
      lock.writeLock().unlock();
    }
  }

  /** Load existing entries to build offset list */
  private void loadExistingEntries() throws IOException {
    try (FileInputStream fis = new FileInputStream(walFile.toFile());
        FileChannel readChannel = fis.getChannel()) {

      long position = 0;
      long fileSize = readChannel.size();

      while (position < fileSize) {
        // Read entry size
        ByteBuffer sizeBuffer = ByteBuffer.allocate(4);
        int bytesRead = readChannel.read(sizeBuffer, position);
        if (bytesRead != 4) {
          break;
        }
        sizeBuffer.flip();
        int entrySize = sizeBuffer.getInt();
        position += 4;

        // Record offset for this entry
        entryOffsets.add(position - 4);

        // Skip to next entry
        position += entrySize;
      }

      currentOffset = position;
      logger.info(
          "Loaded {} existing WAL entries, current offset: {}", entryOffsets.size(), currentOffset);
    }
  }
}
