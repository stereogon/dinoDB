package org.dinodb.storage;

import java.io.Serializable;
import java.nio.ByteBuffer;

/** Represents a single entry in the Write-Ahead Log (WAL) */
public class WALEntry implements Serializable {
  private static final long serialVersionUID = 1L;

  public enum Operation {
    PUT(1),
    DELETE(2);

    private final int code;

    Operation(int code) {
      this.code = code;
    }

    public int getCode() {
      return code;
    }

    public static Operation fromCode(int code) {
      for (Operation op : values()) {
        if (op.code == code) {
          return op;
        }
      }
      throw new IllegalArgumentException("Unknown operation code: " + code);
    }
  }

  private final Operation operation;
  private final String key;
  private final byte[] value;
  private final long timestamp;
  private final int checksum;

  public WALEntry(Operation operation, String key, byte[] value) {
    this.operation = operation;
    this.key = key;
    this.value = value;
    this.timestamp = System.currentTimeMillis();
    this.checksum = calculateChecksum();
  }

  public WALEntry(Operation operation, String key, byte[] value, long timestamp, int checksum) {
    this.operation = operation;
    this.key = key;
    this.value = value;
    this.timestamp = timestamp;
    this.checksum = checksum;
  }

  private int calculateChecksum() {
    int hash = 17;
    hash = 31 * hash + operation.getCode();
    hash = 31 * hash + key.hashCode();
    hash = 31 * hash + (value != null ? java.util.Arrays.hashCode(value) : 0);
    hash = 31 * hash + Long.hashCode(timestamp);
    return hash;
  }

  public boolean isValid() {
    return calculateChecksum() == checksum;
  }

  public byte[] serialize() {
    ByteBuffer buffer = ByteBuffer.allocate(calculateSerializedSize());

    // Write operation code (4 bytes)
    buffer.putInt(operation.getCode());

    // Write key length and key (4 + key.length bytes)
    byte[] keyBytes = key.getBytes();
    buffer.putInt(keyBytes.length);
    buffer.put(keyBytes);

    // Write value length and value (4 + value.length bytes)
    if (value != null) {
      buffer.putInt(value.length);
      buffer.put(value);
    } else {
      buffer.putInt(-1); // -1 indicates null value
    }

    // Write timestamp (8 bytes)
    buffer.putLong(timestamp);

    // Write checksum (4 bytes)
    buffer.putInt(checksum);

    return buffer.array();
  }

  public static WALEntry deserialize(byte[] data) {
    ByteBuffer buffer = ByteBuffer.wrap(data);

    // Read operation code
    Operation operation = Operation.fromCode(buffer.getInt());

    // Read key
    int keyLength = buffer.getInt();
    byte[] keyBytes = new byte[keyLength];
    buffer.get(keyBytes);
    String key = new String(keyBytes);

    // Read value
    int valueLength = buffer.getInt();
    byte[] value = null;
    if (valueLength >= 0) {
      value = new byte[valueLength];
      buffer.get(value);
    }

    // Read timestamp
    long timestamp = buffer.getLong();

    // Read checksum
    int checksum = buffer.getInt();

    return new WALEntry(operation, key, value, timestamp, checksum);
  }

  private int calculateSerializedSize() {
    int size = 4; // operation code
    size += 4 + key.getBytes().length; // key length + key
    size += 4; // value length
    if (value != null) {
      size += value.length; // value
    }
    size += 8; // timestamp
    size += 4; // checksum
    return size;
  }

  // Getters
  public Operation getOperation() {
    return operation;
  }

  public String getKey() {
    return key;
  }

  public byte[] getValue() {
    return value;
  }

  public long getTimestamp() {
    return timestamp;
  }

  public int getChecksum() {
    return checksum;
  }

  @Override
  public String toString() {
    return String.format(
        "WALEntry{op=%s, key='%s', valueLen=%d, ts=%d}",
        operation, key, value != null ? value.length : 0, timestamp);
  }
}
