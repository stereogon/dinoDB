package org.dinodb.storage.impl;

import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import org.dinodb.storage.Memtable;

public class SkiplistBasedMemtable<K extends Comparable<K>, V> implements Memtable<K, V> {
  private final Map<K, V> skipListMap = new ConcurrentSkipListMap<>();
  private final int maxSize;

  public SkiplistBasedMemtable(int maxSize) {
    this.maxSize = maxSize;
  }

  @Override
  public void put(K key, V value) {
    if (skipListMap.size() == maxSize) {
      throw new IllegalStateException("Memtable is full, consider flushing.");
    }

    skipListMap.put(key, value);
  }

  @Override
  public V get(K key) {
    return skipListMap.get(key);
  }

  @Override
  public V remove(K key) {
    return skipListMap.remove(key);
  }

  @Override
  public boolean containsKey(K key) {
    return skipListMap.containsKey(key);
  }

  @Override
  public void clear() {
    skipListMap.clear();
  }

  @Override
  public int size() {
    return skipListMap.size();
  }

  @Override
  public boolean isEmpty() {
    return skipListMap.isEmpty();
  }
}
