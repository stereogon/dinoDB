package org.dinodb.storage.impl;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.dinodb.ds.FractalTreeMap;
import org.dinodb.storage.Memtable;

/**
 * Memtable implementation using FractalTreeMap (B-tree variant)
 */
public class FractalTreeBasedMemtable<K extends Comparable<K>, V> implements Memtable<K, V> {
  private final FractalTreeMap<K, V> fractalTree;
  private final ReadWriteLock lock = new ReentrantReadWriteLock();
  private final int maxSize;

  public FractalTreeBasedMemtable(int maxSize) {
    this.fractalTree = new FractalTreeMap<>();
    this.maxSize = maxSize;
  }

  @Override
  public void put(K key, V value) {
    lock.writeLock().lock();
    try {
      if (fractalTree.size() == maxSize) {
        throw new IllegalStateException("Memtable is full, consider flushing.");
      }

      fractalTree.put(key, value);
    } finally {
      lock.writeLock().unlock();
    }
  }

  @Override
  public V get(K key) {
    lock.readLock().lock();
    try {
      return fractalTree.get(key);
    } finally {
      lock.readLock().unlock();
    }
  }

  @Override
  public V remove(K key) {
    lock.writeLock().lock();
    try {
      return fractalTree.remove(key);
    } finally {
      lock.writeLock().unlock();
    }
  }

  @Override
  public boolean containsKey(K key) {
    lock.readLock().lock();
    try {
      return fractalTree.containsKey(key);
    } finally {
      lock.readLock().unlock();
    }
  }

  @Override
  public void clear() {
    lock.writeLock().lock();
    try {
      fractalTree.clear();
    } finally {
      lock.writeLock().unlock();
    }
  }

  @Override
  public int size() {
    lock.readLock().lock();
    try {
      return fractalTree.size();
    } finally {
      lock.readLock().unlock();
    }
  }

  @Override
  public boolean isEmpty() {
    lock.readLock().lock();
    try {
      return fractalTree.isEmpty();
    } finally {
      lock.readLock().unlock();
    }
  }

  /**
   * Get all entries in the memtable
   * Note: This returns a snapshot of the current state
   */
  public Set<Map.Entry<K, V>> entrySet() {
    lock.readLock().lock();
    try {
      return fractalTree.entrySet();
    } finally {
      lock.readLock().unlock();
    }
  }

  /**
   * Get the height of the fractal tree
   */
  public int getTreeHeight() {
    lock.readLock().lock();
    try {
      return fractalTree.getHeight();
    } finally {
      lock.readLock().unlock();
    }
  }

  /**
   * Validate the tree structure
   */
  public boolean isValidTree() {
    lock.readLock().lock();
    try {
      return fractalTree.isValid();
    } finally {
      lock.readLock().unlock();
    }
  }

  /**
   * Get tree statistics
   */
  public Map<String, Object> getTreeStats() {
    lock.readLock().lock();
    try {
      Map<String, Object> stats = new java.util.HashMap<>();
      stats.put("size", fractalTree.size());
      stats.put("height", fractalTree.getHeight());
      stats.put("isValid", fractalTree.isValid());
      stats.put("isEmpty", fractalTree.isEmpty());
      return stats;
    } finally {
      lock.readLock().unlock();
    }
  }
}
