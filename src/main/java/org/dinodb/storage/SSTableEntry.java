package org.dinodb.storage;

import java.io.Serializable;
import java.nio.ByteBuffer;

/** Represents a single entry in an SSTable */
public class SSTableEntry implements Serializable {
  private static final long serialVersionUID = 1L;

  private final String key;
  private final byte[] value;
  private final long timestamp;
  private final boolean isDeleted;

  public SSTableEntry(String key, byte[] value, long timestamp, boolean isDeleted) {
    this.key = key;
    this.value = value;
    this.timestamp = timestamp;
    this.isDeleted = isDeleted;
  }

  public byte[] serialize() {
    int valueLength = (value != null) ? value.length : 0;
    ByteBuffer buffer = ByteBuffer.allocate(calculateSerializedSize());

    // Write key length and key (4 + key.length bytes)
    byte[] keyBytes = key.getBytes();
    buffer.putInt(keyBytes.length);
    buffer.put(keyBytes);

    // Write value length and value (4 + value.length bytes)
    buffer.putInt(valueLength);
    if (value != null) {
      buffer.put(value);
    }

    // Write timestamp (8 bytes)
    buffer.putLong(timestamp);

    // Write deletion flag (1 byte)
    buffer.put((byte) (isDeleted ? 1 : 0));

    return buffer.array();
  }

  public static SSTableEntry deserialize(byte[] data) {
    ByteBuffer buffer = ByteBuffer.wrap(data);

    // Read key
    int keyLength = buffer.getInt();
    byte[] keyBytes = new byte[keyLength];
    buffer.get(keyBytes);
    String key = new String(keyBytes);

    // Read value
    int valueLength = buffer.getInt();
    byte[] value = null;
    if (valueLength > 0) {
      value = new byte[valueLength];
      buffer.get(value);
    }

    // Read timestamp
    long timestamp = buffer.getLong();

    // Read deletion flag
    boolean isDeleted = buffer.get() == 1;

    return new SSTableEntry(key, value, timestamp, isDeleted);
  }

  private int calculateSerializedSize() {
    int size = 4 + key.getBytes().length; // key length + key
    size += 4; // value length
    if (value != null) {
      size += value.length; // value
    }
    size += 8; // timestamp
    size += 1; // deletion flag
    return size;
  }

  // Getters
  public String getKey() {
    return key;
  }

  public byte[] getValue() {
    return value;
  }

  public long getTimestamp() {
    return timestamp;
  }

  public boolean isDeleted() {
    return isDeleted;
  }

  @Override
  public String toString() {
    return String.format(
        "SSTableEntry{key='%s', valueLen=%d, ts=%d, deleted=%s}",
        key, value != null ? value.length : 0, timestamp, isDeleted);
  }
}
