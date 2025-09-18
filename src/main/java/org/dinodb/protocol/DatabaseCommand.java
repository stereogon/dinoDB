package org.dinodb.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Database command protocol for client-server communication
 */
public class DatabaseCommand {
  public enum CommandType {
    PUT(1),
    GET(2),
    DELETE(3),
    CONTAINS(4),
    SIZE(5),
    CLEAR(6),
    STATS(7),
    PING(8),
    QUIT(9);

    private final int code;

    CommandType(int code) {
      this.code = code;
    }

    public int getCode() {
      return code;
    }

    public static CommandType fromCode(int code) {
      for (CommandType type : values()) {
        if (type.code == code) {
          return type;
        }
      }
      throw new IllegalArgumentException("Unknown command code: " + code);
    }
  }

  public enum ResponseType {
    SUCCESS(1),
    ERROR(2),
    NOT_FOUND(3),
    FOUND(4);

    private final int code;

    ResponseType(int code) {
      this.code = code;
    }

    public int getCode() {
      return code;
    }

    public static ResponseType fromCode(int code) {
      for (ResponseType type : values()) {
        if (type.code == code) {
          return type;
        }
      }
      throw new IllegalArgumentException("Unknown response code: " + code);
    }
  }

  private final CommandType commandType;
  private final String key;
  private final byte[] value;
  private final long timestamp;

  public DatabaseCommand(CommandType commandType, String key, byte[] value) {
    this.commandType = commandType;
    this.key = key;
    this.value = value;
    this.timestamp = System.currentTimeMillis();
  }

  public DatabaseCommand(CommandType commandType, String key) {
    this(commandType, key, null);
  }

  public DatabaseCommand(CommandType commandType) {
    this(commandType, null, null);
  }

  public byte[] serialize() {
    int keyLength = (key != null) ? key.getBytes(StandardCharsets.UTF_8).length : 0;
    int valueLength = (value != null) ? value.length : 0;

    int totalSize = 1 + 4 + 4 + keyLength + 4 + valueLength + 8; // command + keyLen + key + valueLen + value +
                                                                 // timestamp

    ByteBuffer buffer = ByteBuffer.allocate(totalSize);

    // Write command type
    buffer.put((byte) commandType.getCode());

    // Write key length and key
    buffer.putInt(keyLength);
    if (key != null) {
      buffer.put(key.getBytes(StandardCharsets.UTF_8));
    }

    // Write value length and value
    buffer.putInt(valueLength);
    if (value != null) {
      buffer.put(value);
    }

    // Write timestamp
    buffer.putLong(timestamp);

    return buffer.array();
  }

  public static DatabaseCommand deserialize(byte[] data) {
    ByteBuffer buffer = ByteBuffer.wrap(data);

    // Read command type
    CommandType commandType = CommandType.fromCode(buffer.get() & 0xFF);

    // Read key
    int keyLength = buffer.getInt();
    String key = null;
    if (keyLength > 0) {
      byte[] keyBytes = new byte[keyLength];
      buffer.get(keyBytes);
      key = new String(keyBytes, StandardCharsets.UTF_8);
    }

    // Read value
    int valueLength = buffer.getInt();
    byte[] value = null;
    if (valueLength > 0) {
      value = new byte[valueLength];
      buffer.get(value);
    }

    // Read timestamp (not used in constructor)
    buffer.getLong();

    return new DatabaseCommand(commandType, key, value);
  }

  // Getters
  public CommandType getCommandType() {
    return commandType;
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

  @Override
  public String toString() {
    return String.format("DatabaseCommand{type=%s, key='%s', valueLen=%d, timestamp=%d}",
        commandType, key, value != null ? value.length : 0, timestamp);
  }
}
