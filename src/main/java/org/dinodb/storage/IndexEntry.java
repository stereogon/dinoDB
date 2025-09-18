package org.dinodb.storage;

import java.io.Serializable;

/**
 * Represents an index entry pointing to a key in an SSTable
 */
public class IndexEntry implements Serializable {
  private static final long serialVersionUID = 1L;

  private final String key;
  private final long offset;
  private final int size;

  public IndexEntry(String key, long offset, int size) {
    this.key = key;
    this.offset = offset;
    this.size = size;
  }

  // Getters
  public String getKey() {
    return key;
  }

  public long getOffset() {
    return offset;
  }

  public int getSize() {
    return size;
  }

  @Override
  public String toString() {
    return String.format("IndexEntry{key='%s', offset=%d, size=%d}", key, offset, size);
  }
}
