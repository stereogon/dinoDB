package org.dinodb.ds;

import java.util.*;

/**
 * Fractal Tree Map implementation (B-tree variant) This is a self-balancing tree that maintains
 * sorted order and allows efficient insertion, deletion, and lookup
 */
public class FractalTreeMap<K extends Comparable<K>, V> extends AbstractMap<K, V> {
  private static final int MAX_KEYS_PER_NODE = 4;
  private static final int MIN_KEYS_PER_NODE = MAX_KEYS_PER_NODE / 2;

  private TreeNode root;
  private int size;

  public FractalTreeMap() {
    this.root = new TreeNode();
    this.size = 0;
  }

  private class TreeNode {
    List<K> keys;
    List<V> values;
    List<TreeNode> children;
    TreeNode parent;
    boolean isLeaf;

    TreeNode() {
      this.keys = new ArrayList<>();
      this.values = new ArrayList<>();
      this.children = new ArrayList<>();
      this.parent = null;
      this.isLeaf = true;
    }

    TreeNode(TreeNode parent) {
      this();
      this.parent = parent;
    }

    boolean isLeaf() {
      return isLeaf;
    }

    boolean isFull() {
      return keys.size() >= MAX_KEYS_PER_NODE;
    }

    boolean isUnderflow() {
      return keys.size() < MIN_KEYS_PER_NODE;
    }

    int getKeyCount() {
      return keys.size();
    }

    int getChildCount() {
      return children.size();
    }

    // Find the index where a key should be inserted
    int findInsertIndex(K key) {
      int index = 0;
      while (index < keys.size() && key.compareTo(keys.get(index)) > 0) {
        index++;
      }
      return index;
    }

    // Find the index of a key
    int findKeyIndex(K key) {
      for (int i = 0; i < keys.size(); i++) {
        if (keys.get(i).compareTo(key) == 0) {
          return i;
        }
      }
      return -1;
    }

    // Insert key-value pair at the given index
    void insertKeyValue(int index, K key, V value) {
      keys.add(index, key);
      values.add(index, value);
    }

    // Remove key-value pair at the given index
    V removeKeyValue(int index) {
      keys.remove(index);
      return values.remove(index);
    }

    // Get the child node that should contain the given key
    TreeNode getChildForKey(K key) {
      if (children.isEmpty()) {
        return this; // defensive: no children, return current node
      }
      int index = findInsertIndex(key);
      if (index >= children.size()) {
        index = children.size() - 1;
      }
      return children.get(index);
    }
  }

  @Override
  public V put(K key, V value) {
    if (key == null) {
      throw new NullPointerException("Key cannot be null");
    }

    // Check if key already exists
    V existingValue = get(key);
    if (existingValue != null) {
      // Update existing key
      updateExistingKey(root, key, value);
      return existingValue;
    }

    // Insert new key
    insertKey(root, key, value);
    size++;
    return null;
  }

  private void insertKey(TreeNode node, K key, V value) {
    if (node.isLeaf()) {
      // Insert into leaf node
      int index = node.findInsertIndex(key);
      node.insertKeyValue(index, key, value);

      // Check if node needs to be split
      if (node.isFull()) {
        splitNode(node);
      }
    } else {
      // Find appropriate child and insert recursively
      TreeNode child = node.getChildForKey(key);
      insertKey(child, key, value);
    }
  }

  private void updateExistingKey(TreeNode node, K key, V value) {
    if (node.isLeaf()) {
      int index = node.findKeyIndex(key);
      if (index != -1) {
        node.values.set(index, value);
      }
    } else {
      TreeNode child = node.getChildForKey(key);
      updateExistingKey(child, key, value);
    }
  }

  private void splitNode(TreeNode node) {
    if (!node.isFull()) {
      return;
    }

    // Create new node for the right half
    TreeNode newNode = new TreeNode(node.parent);
    newNode.isLeaf = node.isLeaf();

    // Correct B-tree split logic
    int origSize = node.keys.size();
    int mid = origSize / 2; // middle index to promote

    // middle key/value to promote
    K middleKey = node.keys.get(mid);
    V middleValue = node.values.get(mid);

    // Move keys/values after mid into newNode
    for (int i = mid + 1; i < origSize; i++) {
      newNode.keys.add(node.keys.get(i));
      newNode.values.add(node.values.get(i));
    }

    // If internal, move children after mid into newNode
    if (!node.isLeaf()) {
      for (int i = mid + 1; i < node.children.size(); i++) {
        TreeNode child = node.children.get(i);
        child.parent = newNode;
        newNode.children.add(child);
      }
    }

    // Remove moved keys/values from original node (from end down to mid)
    for (int i = origSize - 1; i >= mid; i--) {
      node.keys.remove(i);
      node.values.remove(i);
    }

    // Remove moved children from original node if not leaf
    if (!node.isLeaf()) {
      for (int i = node.children.size() - 1; i >= mid + 1; i--) {
        node.children.remove(i);
      }
    }

    // Insert middle key into parent
    if (node.parent == null) {
      TreeNode newRoot = new TreeNode();
      newRoot.isLeaf = false;
      newRoot.keys.add(middleKey);
      newRoot.values.add(middleValue);
      newRoot.children.add(node);
      newRoot.children.add(newNode);
      node.parent = newRoot;
      newNode.parent = newRoot;
      root = newRoot;
    } else {
      TreeNode parent = node.parent;
      // Prefer to insert based on the parent's child index to keep children aligned
      int nodeIndex = parent.children.indexOf(node);
      int insertIndex;
      if (nodeIndex != -1) {
        insertIndex = nodeIndex;
      } else {
        // Fallback: find insert position by key
        insertIndex = parent.findInsertIndex(middleKey);
        if (parent.children.isEmpty()) {
          parent.children.add(node);
          nodeIndex = parent.children.indexOf(node);
        }
      }

      parent.insertKeyValue(insertIndex, middleKey, middleValue);
      parent.children.add(insertIndex + 1, newNode);
      newNode.parent = parent;

      if (parent.isFull()) {
        splitNode(parent);
      }
    }
  }

  @Override
  public V get(Object key) {
    if (key == null) {
      return null;
    }
    return findKey(root, (K) key);
  }

  private V findKey(TreeNode node, K key) {
    if (node == null) {
      return null;
    }

    // Check if key exists in this node
    int keyIndex = node.findKeyIndex(key);
    if (keyIndex != -1) {
      return node.values.get(keyIndex);
    }

    // If leaf node, key doesn't exist
    if (node.isLeaf()) {
      return null;
    }

    // Search in appropriate child
    TreeNode child = node.getChildForKey(key);
    return findKey(child, key);
  }

  @Override
  public V remove(Object key) {
    if (key == null) {
      return null;
    }

    V value = findKey(root, (K) key);
    if (value != null) {
      deleteKey(root, (K) key);
      size--;
    }
    return value;
  }

  private void deleteKey(TreeNode node, K key) {
    if (node == null) {
      return;
    }

    int keyIndex = node.findKeyIndex(key);

    if (keyIndex != -1) {
      // Key found in this node
      if (node.isLeaf()) {
        // Simple deletion from leaf
        node.removeKeyValue(keyIndex);

        // Check if node needs rebalancing
        if (node.isUnderflow() && node.parent != null) {
          rebalanceNode(node);
        }
      } else {
        // Key is in internal node, need to replace with predecessor or successor
        TreeNode predecessor = findPredecessor(node, keyIndex);
        if (predecessor != null) {
          // Replace with predecessor
          K predKey = predecessor.keys.get(predecessor.keys.size() - 1);
          V predValue = predecessor.values.get(predecessor.values.size() - 1);

          node.keys.set(keyIndex, predKey);
          node.values.set(keyIndex, predValue);

          // Delete predecessor
          deleteKey(predecessor, predKey);
        }
      }
    } else {
      // Key not in this node, search in child
      if (node.isLeaf()) {
        return; // Key doesn't exist
      }

      TreeNode child = node.getChildForKey(key);
      deleteKey(child, key);
    }
  }

  private TreeNode findPredecessor(TreeNode node, int keyIndex) {
    TreeNode current = node.children.get(keyIndex);
    while (!current.isLeaf()) {
      current = current.children.get(current.children.size() - 1);
    }
    return current;
  }

  private void rebalanceNode(TreeNode node) {
    if (node == null || node.parent == null) {
      return;
    }

    TreeNode parent = node.parent;
    int nodeIndex = parent.children.indexOf(node);

    // Try to borrow from left sibling
    if (nodeIndex > 0) {
      TreeNode leftSibling = parent.children.get(nodeIndex - 1);
      if (leftSibling.keys.size() > MIN_KEYS_PER_NODE) {
        borrowFromLeftSibling(node, leftSibling, parent, nodeIndex - 1);
        return;
      }
    }

    // Try to borrow from right sibling
    if (nodeIndex < parent.children.size() - 1) {
      TreeNode rightSibling = parent.children.get(nodeIndex + 1);
      if (rightSibling.keys.size() > MIN_KEYS_PER_NODE) {
        borrowFromRightSibling(node, rightSibling, parent, nodeIndex);
        return;
      }
    }

    // Merge with sibling
    if (nodeIndex > 0) {
      // Merge with left sibling
      TreeNode leftSibling = parent.children.get(nodeIndex - 1);
      mergeNodes(leftSibling, node, parent, nodeIndex - 1);
    } else if (nodeIndex < parent.children.size() - 1) {
      // Merge with right sibling
      TreeNode rightSibling = parent.children.get(nodeIndex + 1);
      mergeNodes(node, rightSibling, parent, nodeIndex);
    }
  }

  private void borrowFromLeftSibling(
      TreeNode node, TreeNode leftSibling, TreeNode parent, int parentKeyIndex) {
    // Move key from parent to node
    K parentKey = parent.keys.get(parentKeyIndex);
    V parentValue = parent.values.get(parentKeyIndex);
    node.keys.add(0, parentKey);
    node.values.add(0, parentValue);

    // Move key from left sibling to parent
    K siblingKey = leftSibling.keys.remove(leftSibling.keys.size() - 1);
    V siblingValue = leftSibling.values.remove(leftSibling.values.size() - 1);
    parent.keys.set(parentKeyIndex, siblingKey);
    parent.values.set(parentKeyIndex, siblingValue);

    // Move child if not leaf
    if (!node.isLeaf()) {
      TreeNode child = leftSibling.children.remove(leftSibling.children.size() - 1);
      child.parent = node;
      node.children.add(0, child);
    }
  }

  private void borrowFromRightSibling(
      TreeNode node, TreeNode rightSibling, TreeNode parent, int parentKeyIndex) {
    // Move key from parent to node
    K parentKey = parent.keys.get(parentKeyIndex);
    V parentValue = parent.values.get(parentKeyIndex);
    node.keys.add(parentKey);
    node.values.add(parentValue);

    // Move key from right sibling to parent
    K siblingKey = rightSibling.keys.remove(0);
    V siblingValue = rightSibling.values.remove(0);
    parent.keys.set(parentKeyIndex, siblingKey);
    parent.values.set(parentKeyIndex, siblingValue);

    // Move child if not leaf
    if (!node.isLeaf()) {
      TreeNode child = rightSibling.children.remove(0);
      child.parent = node;
      node.children.add(child);
    }
  }

  private void mergeNodes(
      TreeNode leftNode, TreeNode rightNode, TreeNode parent, int parentKeyIndex) {
    // Move key from parent to left node
    K parentKey = parent.keys.get(parentKeyIndex);
    V parentValue = parent.values.get(parentKeyIndex);
    leftNode.keys.add(parentKey);
    leftNode.values.add(parentValue);

    // Move all keys and values from right node to left node
    leftNode.keys.addAll(rightNode.keys);
    leftNode.values.addAll(rightNode.values);

    // Move children if not leaf
    if (!leftNode.isLeaf()) {
      for (TreeNode child : rightNode.children) {
        child.parent = leftNode;
        leftNode.children.add(child);
      }
    }

    // Remove key and right node from parent
    parent.keys.remove(parentKeyIndex);
    parent.values.remove(parentKeyIndex);
    parent.children.remove(parentKeyIndex + 1);

    // Check if parent needs rebalancing
    if (parent.isUnderflow() && parent.parent != null) {
      rebalanceNode(parent);
    }

    // If parent is root and empty, make left node the new root
    if (parent == root && parent.keys.isEmpty()) {
      root = leftNode;
      leftNode.parent = null;
    }
  }

  @Override
  public int size() {
    return size;
  }

  @Override
  public boolean isEmpty() {
    return size == 0;
  }

  @Override
  public boolean containsKey(Object key) {
    return get(key) != null;
  }

  @Override
  public Set<Entry<K, V>> entrySet() {
    Set<Entry<K, V>> entrySet = new HashSet<>();
    buildEntrySet(root, entrySet);
    return entrySet;
  }

  private void buildEntrySet(TreeNode node, Set<Entry<K, V>> entrySet) {
    if (node == null) {
      return;
    }

    // Add all key-value pairs from this node
    for (int i = 0; i < node.keys.size(); i++) {
      entrySet.add(new AbstractMap.SimpleEntry<>(node.keys.get(i), node.values.get(i)));
    }

    // Recursively add from children
    for (TreeNode child : node.children) {
      buildEntrySet(child, entrySet);
    }
  }

  @Override
  public void clear() {
    root = new TreeNode();
    size = 0;
  }

  // Utility method to get tree height
  public int getHeight() {
    if (root == null) {
      return 0;
    }
    // Consider empty tree (no keys) to have height 0
    if (root.isLeaf() && root.keys.isEmpty()) {
      return 0;
    }
    return getHeight(root);
  }

  private int getHeight(TreeNode node) {
    if (node == null) {
      return 0;
    }
    if (node.isLeaf()) {
      return 1;
    }
    return 1 + getHeight(node.children.get(0));
  }

  // Utility method to validate tree structure
  public boolean isValid() {
    return isValid(root, null, null);
  }

  private boolean isValid(TreeNode node, K minKey, K maxKey) {
    if (node == null) {
      return true;
    }

    // Check key count
    if (node.keys.size() > MAX_KEYS_PER_NODE
        || (node != root && node.keys.size() < MIN_KEYS_PER_NODE)) {
      System.err.println(
          "isValid failed: key count invalid for node keys="
              + node.keys
              + " parent="
              + (node.parent != null));
      System.err.println(dumpTree());
      return false;
    }

    // Check key ordering
    for (int i = 0; i < node.keys.size() - 1; i++) {
      if (node.keys.get(i).compareTo(node.keys.get(i + 1)) >= 0) {
        System.err.println("isValid failed: key ordering invalid in node keys=" + node.keys);
        System.err.println(dumpTree());
        return false;
      }
    }

    // Check bounds
    if (minKey != null && !node.keys.isEmpty() && node.keys.get(0).compareTo(minKey) <= 0) {
      System.err.println(
          "isValid failed: min bound violated. minKey=" + minKey + " node.keys=" + node.keys);
      System.err.println(dumpTree());
      return false;
    }
    if (maxKey != null
        && !node.keys.isEmpty()
        && node.keys.get(node.keys.size() - 1).compareTo(maxKey) >= 0) {
      System.err.println(
          "isValid failed: max bound violated. maxKey=" + maxKey + " node.keys=" + node.keys);
      System.err.println(dumpTree());
      return false;
    }

    // Check children count
    if (!node.isLeaf() && node.children.size() != node.keys.size() + 1) {
      System.err.println(
          "isValid failed: children count mismatch. keys="
              + node.keys
              + " childrenCount="
              + node.children.size());
      System.err.println(dumpTree());
      return false;
    }

    // Recursively check children
    for (int i = 0; i < node.children.size(); i++) {
      K childMinKey = (i == 0) ? minKey : node.keys.get(i - 1);
      K childMaxKey = (i == node.children.size() - 1) ? maxKey : node.keys.get(i);
      if (!isValid(node.children.get(i), childMinKey, childMaxKey)) {
        return false;
      }
    }

    return true;
  }

  // Dump tree structure for debugging
  private String dumpTree() {
    StringBuilder sb = new StringBuilder();
    sb.append("Tree dump:\n");
    dumpNode(root, sb, 0);
    return sb.toString();
  }

  private void dumpNode(TreeNode node, StringBuilder sb, int level) {
    if (node == null) return;
    sb.append("  ".repeat(Math.max(0, level)))
        .append("Node keys=")
        .append(node.keys)
        .append(" leaf=")
        .append(node.isLeaf())
        .append("\n");
    for (TreeNode child : node.children) {
      dumpNode(child, sb, level + 1);
    }
  }
}
