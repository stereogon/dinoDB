package org.dinodb.storage.impl;

import org.dinodb.storage.Memtable;

public class FractalTreeBasedMemtable<K, V> implements Memtable<K, V> {
  // TODO
  @Override
  public void put(K key, V value) {}

  @Override
  public V get(K key) {
    return null;
  }

  @Override
  public V remove(K key) {
    return null;
  }

  @Override
  public boolean containsKey(K key) {
    return false;
  }

  @Override
  public void clear() {}

  @Override
  public int size() {
    return 0;
  }

  @Override
  public boolean isEmpty() {
    return false;
  }
}
