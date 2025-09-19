package org.dinodb.ds;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@Disabled("FractalTreeMap tests disabled: using RedBlackTree memtable instead")
public class FractalTreeMapTest {
  private FractalTreeMap<String, String> tree;

  @BeforeEach
  void setUp() {
    tree = new FractalTreeMap<>();
  }

  @Test
  void testBasicOperations() {
    // Test put and get
    tree.put("key1", "value1");
    tree.put("key2", "value2");
    tree.put("key3", "value3");

    assertEquals("value1", tree.get("key1"));
    assertEquals("value2", tree.get("key2"));
    assertEquals("value3", tree.get("key3"));
    assertEquals(3, tree.size());
  }

  @Test
  void testContainsKey() {
    tree.put("key1", "value1");

    assertTrue(tree.containsKey("key1"));
    assertFalse(tree.containsKey("nonexistent"));
  }

  @Test
  void testRemove() {
    tree.put("key1", "value1");
    tree.put("key2", "value2");
    tree.put("key3", "value3");

    assertEquals("value2", tree.remove("key2"));
    assertNull(tree.get("key2"));
    assertFalse(tree.containsKey("key2"));
    assertEquals(2, tree.size());
  }

  @Test
  void testUpdate() {
    tree.put("key1", "value1");
    assertEquals("value1", tree.put("key1", "updated_value1"));
    assertEquals("updated_value1", tree.get("key1"));
    assertEquals(1, tree.size());
  }

  @Test
  void testClear() {
    tree.put("key1", "value1");
    tree.put("key2", "value2");

    tree.clear();
    assertTrue(tree.isEmpty());
    assertEquals(0, tree.size());
    assertNull(tree.get("key1"));
  }

  @Test
  void testEntrySet() {
    tree.put("key1", "value1");
    tree.put("key2", "value2");
    tree.put("key3", "value3");

    Set<Map.Entry<String, String>> entries = tree.entrySet();
    assertEquals(3, entries.size());

    assertTrue(
        entries.stream().anyMatch(e -> e.getKey().equals("key1") && e.getValue().equals("value1")));
    assertTrue(
        entries.stream().anyMatch(e -> e.getKey().equals("key2") && e.getValue().equals("value2")));
    assertTrue(
        entries.stream().anyMatch(e -> e.getKey().equals("key3") && e.getValue().equals("value3")));
  }

  @Test
  void testTreeStructure() {
    // Add many keys to test tree structure
    for (int i = 0; i < 100; i++) {
      tree.put("key" + i, "value" + i);
    }

    // Verify all keys are present
    for (int i = 0; i < 100; i++) {
      assertEquals("value" + i, tree.get("key" + i));
    }

    // Verify tree is valid
    assertTrue(tree.isValid());

    // Verify size
    assertEquals(100, tree.size());
  }

  @Test
  void testTreeHeight() {
    // Empty tree should have height 0
    assertEquals(0, tree.getHeight());

    // Add some keys and check height
    tree.put("key1", "value1");
    assertTrue(tree.getHeight() > 0);

    // Add more keys to potentially increase height
    for (int i = 2; i <= 20; i++) {
      tree.put("key" + i, "value" + i);
    }

    assertTrue(tree.getHeight() > 0);
    assertTrue(tree.isValid());
  }

  @Test
  void testSortedOrder() {
    // Add keys in reverse order
    tree.put("key3", "value3");
    tree.put("key1", "value1");
    tree.put("key2", "value2");
    tree.put("key5", "value5");
    tree.put("key4", "value4");

    // Verify all keys are present
    assertEquals("value1", tree.get("key1"));
    assertEquals("value2", tree.get("key2"));
    assertEquals("value3", tree.get("key3"));
    assertEquals("value4", tree.get("key4"));
    assertEquals("value5", tree.get("key5"));

    // Verify tree is valid (maintains sorted order)
    assertTrue(tree.isValid());
  }

  @Test
  void testDeletionAndRebalancing() {
    // Add many keys
    for (int i = 0; i < 50; i++) {
      tree.put("key" + i, "value" + i);
    }

    // Verify tree is valid before deletion
    assertTrue(tree.isValid());

    // Delete some keys
    for (int i = 10; i < 20; i++) {
      assertEquals("value" + i, tree.remove("key" + i));
    }

    // Verify tree is still valid after deletion
    assertTrue(tree.isValid());

    // Verify remaining keys are still accessible
    for (int i = 0; i < 10; i++) {
      assertEquals("value" + i, tree.get("key" + i));
    }
    for (int i = 20; i < 50; i++) {
      assertEquals("value" + i, tree.get("key" + i));
    }

    // Verify deleted keys are gone
    for (int i = 10; i < 20; i++) {
      assertNull(tree.get("key" + i));
    }
  }

  @Test
  void testNullKey() {
    assertThrows(NullPointerException.class, () -> tree.put(null, "value"));
    assertNull(tree.get(null));
    assertFalse(tree.containsKey(null));
  }
}
