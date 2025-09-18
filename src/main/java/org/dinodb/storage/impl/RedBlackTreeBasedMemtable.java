package org.dinodb.storage.impl;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.dinodb.storage.Memtable;

public class RedBlackTreeBasedMemtable<K extends Comparable<K>, V> implements Memtable<K, V> {
  private final Map<K, V> rbt = new TreeMap<>();
  private final ReadWriteLock lock = new ReentrantReadWriteLock();
  private final int maxSize;

  public RedBlackTreeBasedMemtable(int maxSize) {
    this.maxSize = maxSize;
  }

  @Override
  public void put(K key, V value) {
    lock.writeLock().lock();
    try {
      if (rbt.size() == maxSize) {
        throw new IllegalStateException("Memtable is full, consider flushing.");
      }

      rbt.put(key, value);
    } finally {
      lock.writeLock().unlock();
    }
  }

  @Override
  public V get(K key) {
    lock.readLock().lock();
    try {
      return rbt.get(key);
    } finally {
      lock.readLock().unlock();
    }
  }

  @Override
  public V remove(K key) {
    lock.writeLock().lock();
    try {
      return rbt.remove(key);
    } finally {
      lock.writeLock().unlock();
    }
  }

  @Override
  public boolean containsKey(K key) {
    lock.readLock().lock();
    try {
      return rbt.containsKey(key);
    } finally {
      lock.readLock().unlock();
    }
  }

  @Override
  public void clear() {
    lock.writeLock().lock();
    try {
      rbt.clear();
    } finally {
      lock.writeLock().unlock();
    }
  }

  @Override
  public int size() {
    lock.readLock().lock();
    try {
      return rbt.size();
    } finally {
      lock.readLock().unlock();
    }
  }

  @Override
  public boolean isEmpty() {
    lock.readLock().lock();
    try {
      return rbt.isEmpty();
    } finally {
      lock.readLock().unlock();
    }
  }

  /**
   * Get all entries in the memtable
   * Note: This returns a snapshot of the current state
   */
  public java.util.Set<java.util.Map.Entry<K, V>> entrySet() {
    lock.readLock().lock();
    try {
      return new java.util.HashSet<>(rbt.entrySet());
    } finally {
      lock.readLock().unlock();
    }
  }
}
