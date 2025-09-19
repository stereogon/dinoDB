package org.dinodb.protocol;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

public class DatabaseResponseTest {
  @Test
  public void testStatsSerializationRoundtrip() throws Exception {
    Map<String, Object> stats = new LinkedHashMap<>();
    stats.put("memtableSize", 5);
    stats.put("walEntryCount", 2);

    Map<String, Object> bloom = new LinkedHashMap<>();
    bloom.put("present", true);
    bloom.put("bitSetSize", 1024);
    bloom.put("falsePositiveRate", 0.01);

    List<Object> levelList = new ArrayList<>();
    Map<String, Object> l0 = new LinkedHashMap<>();
    l0.put("sstableCount", 2);
    levelList.add(l0);

    stats.put("bloomFilter", bloom);
    stats.put("levels", levelList);

    DatabaseResponse resp = new DatabaseResponse(DatabaseCommand.ResponseType.SUCCESS, "ok", stats);
    byte[] serialized = resp.serialize();

    DatabaseResponse parsed = DatabaseResponse.deserialize(serialized);
    assertNotNull(parsed);
    Map<String, Object> parsedStats = parsed.getStats();
    assertNotNull(parsedStats);

    assertEquals(5, ((Number) parsedStats.get("memtableSize")).intValue());
    assertEquals(2, ((Number) parsedStats.get("walEntryCount")).intValue());

    assertTrue(parsedStats.get("bloomFilter") instanceof Map);
    Map<?, ?> parsedBloom = (Map<?, ?>) parsedStats.get("bloomFilter");
    assertEquals(Boolean.TRUE, parsedBloom.get("present"));
    assertEquals(1024, ((Number) parsedBloom.get("bitSetSize")).intValue());
    // floating point may be parsed as Double
    Object fpr = parsedBloom.get("falsePositiveRate");
    assertTrue(fpr instanceof Number);
    assertEquals(0.01, ((Number) fpr).doubleValue(), 1e-9);

    assertTrue(parsedStats.get("levels") instanceof List);
    List<?> parsedLevels = (List<?>) parsedStats.get("levels");
    assertEquals(1, parsedLevels.size());
    Object firstLevel = parsedLevels.get(0);
    assertTrue(firstLevel instanceof Map);
    Map<?, ?> parsedL0 = (Map<?, ?>) firstLevel;
    assertEquals(2, ((Number) parsedL0.get("sstableCount")).intValue());
  }
}
