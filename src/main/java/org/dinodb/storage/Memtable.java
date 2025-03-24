package org.dinodb.storage;

public interface Memtable<K, V> {

  void put(K key, V value);

  V get(K key);

  V remove(K key);

  boolean containsKey(K key);

  void clear();

  int size();

  boolean isEmpty();
}
