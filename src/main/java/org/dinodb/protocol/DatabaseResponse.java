package org.dinodb.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Database response protocol for client-server communication */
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

  public DatabaseResponse(
      DatabaseCommand.ResponseType responseType, String message, Map<String, Object> stats) {
    this.responseType = responseType;
    this.message = message;
    this.value = null;
    this.stats = stats;
    this.timestamp = System.currentTimeMillis();
  }

  public DatabaseResponse(
      DatabaseCommand.ResponseType responseType,
      String message,
      byte[] value,
      Map<String, Object> stats,
      long timestamp) {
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

    int totalSize =
        1
            + 4
            + messageLength
            + 4
            + valueLength
            + 4
            + statsLength
            + 8; // response + msgLen + msg + valueLen + value + statsLen + stats + timestamp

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
    DatabaseCommand.ResponseType responseType =
        DatabaseCommand.ResponseType.fromCode(buffer.get() & 0xFF);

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

  // --- JSON-style serializer for stats (recursive) ---
  private static byte[] serializeStats(Map<String, Object> stats) {
    StringBuilder sb = new StringBuilder();
    serializeValue(stats, sb);
    return sb.toString().getBytes(StandardCharsets.UTF_8);
  }

  @SuppressWarnings("unchecked")
  private static void serializeValue(Object value, StringBuilder sb) {
    if (value == null) {
      sb.append("null");
    } else if (value instanceof String) {
      sb.append('"').append(escapeJson((String) value)).append('"');
    } else if (value instanceof Number || value instanceof Boolean) {
      sb.append(value.toString());
    } else if (value instanceof Map) {
      sb.append('{');
      boolean first = true;
      for (Map.Entry<Object, Object> e : ((Map<Object, Object>) value).entrySet()) {
        if (!first) sb.append(',');
        sb.append('"').append(escapeJson(String.valueOf(e.getKey()))).append('"');
        sb.append(':');
        serializeValue(e.getValue(), sb);
        first = false;
      }
      sb.append('}');
    } else if (value instanceof Collection) {
      sb.append('[');
      boolean first = true;
      for (Object o : (Collection<Object>) value) {
        if (!first) sb.append(',');
        serializeValue(o, sb);
        first = false;
      }
      sb.append(']');
    } else {
      // Fallback: quote string representation
      sb.append('"').append(escapeJson(value.toString())).append('"');
    }
  }

  private static String escapeJson(String s) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"':
          out.append("\\\"");
          break;
        case '\\':
          out.append("\\\\");
          break;
        case '\b':
          out.append("\\b");
          break;
        case '\f':
          out.append("\\f");
          break;
        case '\n':
          out.append("\\n");
          break;
        case '\r':
          out.append("\\r");
          break;
        case '\t':
          out.append("\\t");
          break;
        default:
          if (c < 0x20 || c > 0x7e) {
            out.append(String.format("\\u%04x", (int) c));
          } else {
            out.append(c);
          }
      }
    }
    return out.toString();
  }

  // --- Minimal JSON parser to deserialize stats into nested Maps/Lists ---
  private static Map<String, Object> deserializeStats(byte[] data) {
    String s = new String(data, StandardCharsets.UTF_8).trim();
    if (s.isEmpty()) return null;
    JSONParser parser = new JSONParser(s);
    Object obj = parser.parseValue();
    if (obj instanceof Map) {
      @SuppressWarnings("unchecked")
      Map<String, Object> m = (Map<String, Object>) obj;
      return m;
    }
    return null;
  }

  // Simple recursive descent JSON parser (supports objects, arrays, strings, numbers,
  // true/false/null)
  private static class JSONParser {
    private final String in;
    private int pos = 0;

    JSONParser(String in) {
      this.in = in;
    }

    Object parseValue() {
      skipWhitespace();
      if (pos >= in.length()) return null;
      char c = in.charAt(pos);
      if (c == '{') return parseObject();
      if (c == '[') return parseArray();
      if (c == '"') return parseString();
      if (c == 't' || c == 'f' || c == 'n') return parseLiteral();
      return parseNumber();
    }

    private Map<String, Object> parseObject() {
      Map<String, Object> map = new LinkedHashMap<>();
      expect('{');
      skipWhitespace();
      if (peek() == '}') {
        pos++;
        return map;
      }
      while (true) {
        skipWhitespace();
        String key = parseString();
        skipWhitespace();
        expect(':');
        skipWhitespace();
        Object val = parseValue();
        map.put(key, val);
        skipWhitespace();
        char p = peek();
        if (p == ',') {
          pos++;
          continue;
        } else if (p == '}') {
          pos++;
          break;
        } else {
          throw new RuntimeException("Unexpected character in object: " + p + " at " + pos);
        }
      }
      return map;
    }

    private List<Object> parseArray() {
      List<Object> list = new ArrayList<>();
      expect('[');
      skipWhitespace();
      if (peek() == ']') {
        pos++;
        return list;
      }
      while (true) {
        skipWhitespace();
        Object val = parseValue();
        list.add(val);
        skipWhitespace();
        char p = peek();
        if (p == ',') {
          pos++;
          continue;
        } else if (p == ']') {
          pos++;
          break;
        } else {
          throw new RuntimeException("Unexpected character in array: " + p + " at " + pos);
        }
      }
      return list;
    }

    private String parseString() {
      expect('"');
      StringBuilder sb = new StringBuilder();
      while (pos < in.length()) {
        char c = in.charAt(pos++);
        if (c == '"') break;
        if (c == '\\') {
          if (pos >= in.length()) break;
          char esc = in.charAt(pos++);
          switch (esc) {
            case '"':
              sb.append('"');
              break;
            case '\\':
              sb.append('\\');
              break;
            case '/':
              sb.append('/');
              break;
            case 'b':
              sb.append('\b');
              break;
            case 'f':
              sb.append('\f');
              break;
            case 'n':
              sb.append('\n');
              break;
            case 'r':
              sb.append('\r');
              break;
            case 't':
              sb.append('\t');
              break;
            case 'u':
              String hex = in.substring(pos, pos + 4);
              pos += 4;
              sb.append((char) Integer.parseInt(hex, 16));
              break;
            default:
              sb.append(esc);
          }
        } else {
          sb.append(c);
        }
      }
      return sb.toString();
    }

    private Object parseLiteral() {
      if (in.startsWith("true", pos)) {
        pos += 4;
        return Boolean.TRUE;
      }
      if (in.startsWith("false", pos)) {
        pos += 5;
        return Boolean.FALSE;
      }
      if (in.startsWith("null", pos)) {
        pos += 4;
        return null;
      }
      throw new RuntimeException("Unexpected literal at " + pos);
    }

    private Number parseNumber() {
      int start = pos;
      if (peek() == '-') pos++;
      while (pos < in.length() && Character.isDigit(in.charAt(pos))) pos++;
      boolean isFraction = false;
      if (pos < in.length() && in.charAt(pos) == '.') {
        isFraction = true;
        pos++;
        while (pos < in.length() && Character.isDigit(in.charAt(pos))) pos++;
      }
      if (pos < in.length()) {
        char c = in.charAt(pos);
        if (c == 'e' || c == 'E') {
          isFraction = true;
          pos++;
          if (pos < in.length() && (in.charAt(pos) == '+' || in.charAt(pos) == '-')) pos++;
          while (pos < in.length() && Character.isDigit(in.charAt(pos))) pos++;
        }
      }
      String numStr = in.substring(start, pos);
      try {
        if (isFraction) {
          return Double.parseDouble(numStr);
        } else {
          long v = Long.parseLong(numStr);
          if (v <= Integer.MAX_VALUE && v >= Integer.MIN_VALUE) return (int) v;
          return v;
        }
      } catch (NumberFormatException e) {
        throw new RuntimeException("Invalid number: " + numStr, e);
      }
    }

    private void skipWhitespace() {
      while (pos < in.length()) {
        char c = in.charAt(pos);
        if (c == ' ' || c == '\n' || c == '\r' || c == '\t') pos++;
        else break;
      }
    }

    private char peek() {
      if (pos >= in.length()) return '\0';
      return in.charAt(pos);
    }

    private void expect(char c) {
      if (pos >= in.length() || in.charAt(pos) != c) {
        throw new RuntimeException(
            "Expected '"
                + c
                + "' at "
                + pos
                + " but found '"
                + (pos < in.length() ? in.charAt(pos) : '\0')
                + "'");
      }
      pos++;
    }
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
    return String.format(
        "DatabaseResponse{type=%s, message='%s', valueLen=%d, timestamp=%d}",
        responseType, message, value != null ? value.length : 0, timestamp);
  }
}
