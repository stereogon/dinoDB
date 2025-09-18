package org.dinodb.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Database response protocol for client-server communication
 */
public class DatabaseResponse {
  private final DatabaseCommand.ResponseType responseType;
  private final String message;
  private final byte[] value;
  private final Map<String, Object> stats;
  private final long timestamp;

  public DatabaseResponse(DatabaseCommand.ResponseType responseType, String message, byte[] value) {
    this.responseType = responseType;
    this.message = message;
    this.value = value;
    this.stats = null;
    this.timestamp = System.currentTimeMillis();
  }

  public DatabaseResponse(DatabaseCommand.ResponseType responseType, String message) {
    this(responseType, message, (byte[]) null);
  }

  public DatabaseResponse(DatabaseCommand.ResponseType responseType, String message, Map<String, Object> stats) {
    this.responseType = responseType;
    this.message = message;
    this.value = null;
    this.stats = stats;
    this.timestamp = System.currentTimeMillis();
  }

  public DatabaseResponse(DatabaseCommand.ResponseType responseType, String message, byte[] value,
      Map<String, Object> stats, long timestamp) {
    this.responseType = responseType;
    this.message = message;
    this.value = value;
    this.stats = stats;
    this.timestamp = timestamp;
  }

  public byte[] serialize() {
    int messageLength = (message != null) ? message.getBytes(StandardCharsets.UTF_8).length : 0;
    int valueLength = (value != null) ? value.length : 0;
    int statsLength = (stats != null) ? serializeStats(stats).length : 0;

    int totalSize = 1 + 4 + messageLength + 4 + valueLength + 4 + statsLength + 8; // response + msgLen + msg + valueLen
                                                                                   // + value + statsLen + stats +
                                                                                   // timestamp

    ByteBuffer buffer = ByteBuffer.allocate(totalSize);

    // Write response type
    buffer.put((byte) responseType.getCode());

    // Write message length and message
    buffer.putInt(messageLength);
    if (message != null) {
      buffer.put(message.getBytes(StandardCharsets.UTF_8));
    }

    // Write value length and value
    buffer.putInt(valueLength);
    if (value != null) {
      buffer.put(value);
    }

    // Write stats length and stats
    buffer.putInt(statsLength);
    if (stats != null) {
      buffer.put(serializeStats(stats));
    }

    // Write timestamp
    buffer.putLong(timestamp);

    return buffer.array();
  }

  public static DatabaseResponse deserialize(byte[] data) {
    ByteBuffer buffer = ByteBuffer.wrap(data);

    // Read response type
    DatabaseCommand.ResponseType responseType = DatabaseCommand.ResponseType.fromCode(buffer.get() & 0xFF);

    // Read message
    int messageLength = buffer.getInt();
    String message = null;
    if (messageLength > 0) {
      byte[] messageBytes = new byte[messageLength];
      buffer.get(messageBytes);
      message = new String(messageBytes, StandardCharsets.UTF_8);
    }

    // Read value
    int valueLength = buffer.getInt();
    byte[] value = null;
    if (valueLength > 0) {
      value = new byte[valueLength];
      buffer.get(value);
    }

    // Read stats
    int statsLength = buffer.getInt();
    Map<String, Object> stats = null;
    if (statsLength > 0) {
      byte[] statsBytes = new byte[statsLength];
      buffer.get(statsBytes);
      stats = deserializeStats(statsBytes);
    }

    // Read timestamp
    long timestamp = buffer.getLong();

    return new DatabaseResponse(responseType, message, value, stats, timestamp);
  }

  private byte[] serializeStats(Map<String, Object> stats) {
    // Simple JSON-like serialization for stats
    StringBuilder sb = new StringBuilder();
    sb.append("{");
    boolean first = true;
    for (Map.Entry<String, Object> entry : stats.entrySet()) {
      if (!first) {
        sb.append(",");
      }
      sb.append("\"").append(entry.getKey()).append("\":");
      Object value = entry.getValue();
      if (value instanceof String) {
        sb.append("\"").append(value).append("\"");
      } else {
        sb.append(value);
      }
      first = false;
    }
    sb.append("}");
    return sb.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static Map<String, Object> deserializeStats(byte[] data) {
    // For simplicity, return null for now
    // In a real implementation, you'd parse the JSON
    return null;
  }

  // Getters
  public DatabaseCommand.ResponseType getResponseType() {
    return responseType;
  }

  public String getMessage() {
    return message;
  }

  public byte[] getValue() {
    return value;
  }

  public Map<String, Object> getStats() {
    return stats;
  }

  public long getTimestamp() {
    return timestamp;
  }

  @Override
  public String toString() {
    return String.format("DatabaseResponse{type=%s, message='%s', valueLen=%d, timestamp=%d}",
        responseType, message, value != null ? value.length : 0, timestamp);
  }
}
