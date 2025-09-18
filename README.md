# DinoDB - LSM Tree Implementation

A Java implementation of a Log-Structured Merge Tree (LSM Tree) database with Write-Ahead Logging (WAL) and indexed SSTables.

## Features

### Core Components

1. **Memtable Implementation**

   - Red-Black Tree based memtable with efficient concurrent access
   - ReadWriteLock for optimal read/write performance
   - Configurable size limits with automatic flushing

2. **Write-Ahead Log (WAL)**

   - Durable logging of all operations before memtable updates
   - Automatic recovery on restart
   - Offset tracking for efficient recovery
   - Checksum validation for data integrity

3. **SSTable (Sorted String Table)**

   - Immutable on-disk storage format
   - Built-in index for efficient key lookups
   - Support for deletion markers (tombstones)
   - Level-based organization (L0, L1, L2)

4. **LSM Tree Orchestration**
   - Automatic memtable flushing to SSTables
   - Multi-level storage with proper key ordering
   - Recovery from WAL on startup
   - Statistics and monitoring

## Architecture

```
┌─────────────┐    ┌─────────────┐    ┌─────────────┐
│   Client    │───▶│   LSM Tree  │───▶│   Memtable  │
└─────────────┘    └─────────────┘    └─────────────┘
                           │                   │
                           ▼                   ▼
                   ┌─────────────┐    ┌─────────────┐
                   │     WAL     │    │  SSTable L0 │
                   └─────────────┘    └─────────────┘
                           │                   │
                           ▼                   ▼
                   ┌─────────────┐    ┌─────────────┐
                   │  Recovery   │    │  SSTable L1 │
                   └─────────────┘    └─────────────┘
                                           │
                                           ▼
                                   ┌─────────────┐
                                   │  SSTable L2 │
                                   └─────────────┘
```

## Usage

### Basic Operations

```java
// Initialize LSM Tree
LSMTree lsmTree = new LSMTree("data", 1000); // dataDir, memtableMaxSize

try {
    // Load existing data
    lsmTree.loadExistingSSTables();

    // Put data
    lsmTree.put("key1", "value1".getBytes());
    lsmTree.put("key2", "value2".getBytes());

    // Get data
    byte[] value = lsmTree.get("key1");
    System.out.println("Value: " + new String(value));

    // Check existence
    boolean exists = lsmTree.containsKey("key1");

    // Delete data
    lsmTree.delete("key1");

    // Get statistics
    Map<String, Object> stats = lsmTree.getStats();
    System.out.println("Stats: " + stats);

} finally {
    lsmTree.close();
}
```

### File Structure

```
data/
├── wal.log                    # Write-Ahead Log
├── L0/                        # Level 0 SSTables
│   ├── sstable_1.data
│   ├── sstable_1.index
│   ├── sstable_2.data
│   └── sstable_2.index
├── L1/                        # Level 1 SSTables
│   ├── sstable_3.data
│   └── sstable_3.index
└── L2/                        # Level 2 SSTables
    ├── sstable_4.data
    └── sstable_4.index
```

## Key Features

### Durability

- All operations are logged to WAL before memtable updates
- Automatic recovery on restart from WAL
- Data integrity with checksums

### Performance

- Concurrent read access with ReadWriteLock
- Indexed SSTables for O(log n) lookups
- Efficient memory usage with configurable memtable size

### Scalability

- Multi-level storage architecture
- Automatic memtable flushing
- Support for large datasets

## Configuration

- **Memtable Size**: Controls when memtable flushes to SSTable
- **Data Directory**: Where all data files are stored
- **Levels**: Currently supports L0, L1, L2 levels

## Testing

Run the test suite:

```bash
mvn test
```

The test suite includes:

- Basic CRUD operations
- Memtable flushing
- Recovery testing
- Statistics validation

## Future Enhancements

- [ ] Compaction strategies
- [ ] Bloom filters for faster lookups
- [ ] Compression support
- [ ] More sophisticated merge policies
- [ ] Metrics and monitoring
- [ ] CLI interface

## Dependencies

- Java 8+
- SLF4J for logging
- JUnit 5 for testing

## License

This project is for educational purposes.
