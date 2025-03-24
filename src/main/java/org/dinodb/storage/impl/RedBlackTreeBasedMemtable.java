package org.dinodb.storage.impl;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Semaphore;
import org.dinodb.storage.Memtable;

public class RedBlackTreeBasedMemtable<K extends Comparable<K>, V> implements Memtable<K, V> {
  private final Map<K, V> rbt = new TreeMap<>();
  private final Semaphore mutex = new Semaphore(1);
  private final int maxSize;

  public RedBlackTreeBasedMemtable(int maxSize) {
    this.maxSize = maxSize;
  }

  @Override
  public void put(K key, V value) {
    try {
      mutex.acquire();

      if (rbt.size() == maxSize) {
        throw new IllegalStateException("Memtable is full, consider flushing.");
      }

      rbt.put(key, value);
    } catch (InterruptedException e) {
      handleThreadInterrupted(e);
    } finally {
      mutex.release();
    }
  }

  @Override
  public V get(K key) {
    try {
      mutex.acquire();
      return rbt.get(key);
    } catch (InterruptedException e) {
      handleThreadInterrupted(e);
    } finally {
      mutex.release();
    }

    return null;
  }

  public V remove(K key) {
    try {
      mutex.acquire();
      return rbt.remove(key);
    } catch (InterruptedException e) {
      handleThreadInterrupted(e);
    } finally {
      mutex.release();
    }

    return null;
  }

  @Override
  public boolean containsKey(K key) {
    try {
      mutex.acquire();
      return rbt.containsKey(key);
    } catch (InterruptedException e) {
      handleThreadInterrupted(e);
    } finally {
      mutex.release();
    }

    return false;
  }

  public void clear() {
    try {
      mutex.acquire();
      rbt.clear();
    } catch (InterruptedException e) {
      handleThreadInterrupted(e);
    } finally {
      mutex.release();
    }
  }

  public int size() {
    try {
      mutex.acquire();
      return rbt.size();
    } catch (InterruptedException e) {
      handleThreadInterrupted(e);
    } finally {
      mutex.release();
    }

    return -1;
  }

  public boolean isEmpty() {
    try {
      mutex.acquire();
      return rbt.isEmpty();
    } catch (InterruptedException e) {
      handleThreadInterrupted(e);
    } finally {
      mutex.release();
    }

    return false;
  }

  private void handleThreadInterrupted(InterruptedException e) {
    Thread.currentThread().interrupt();
    throw new RuntimeException("Thread was interrupted while trying to acquire the semaphore", e);
  }
}
