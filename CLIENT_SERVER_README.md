# DinoDB Client-Server Architecture

DinoDB now supports a complete client-server model using Netty for high-performance network communication.

## 🚀 Quick Start

### Start the Database Server

```bash
# Start server with default settings
java -jar dinodb.jar server

# Start server with custom data directory and port
java -jar dinodb.jar server /path/to/data 8080
```

### Connect with Client

```bash
# Connect to localhost:8080
java -jar dinodb.jar client

# Connect to remote server
java -jar dinodb.jar client 192.168.1.100 8080
```

## 🏗️ Architecture

### Server Components

- **DatabaseServer**: Main server class using Netty
- **DatabaseServerHandler**: Handles incoming commands
- **LSMTree Integration**: Full LSM Tree with WAL, SSTables, and Bloom Filters
- **Protocol Handlers**: Length-based message framing

### Client Components

- **DatabaseClient**: Core client for programmatic access
- **DatabaseCLI**: Interactive command-line interface
- **Protocol Support**: Binary protocol for efficient communication

## 📡 Protocol

### Command Types

- `PUT <key> <value>` - Store key-value pair
- `GET <key>` - Retrieve value by key
- `DELETE <key>` - Delete key-value pair
- `CONTAINS <key>` - Check if key exists
- `SIZE` - Get database size
- `CLEAR` - Clear database
- `STATS` - Get database statistics
- `PING` - Test connection
- `QUIT` - Disconnect

### Response Types

- `SUCCESS` - Operation completed successfully
- `ERROR` - Operation failed with error message
- `FOUND` - Key found (for GET/CONTAINS)
- `NOT_FOUND` - Key not found

## 💻 Usage Examples

### Interactive CLI

```bash
$ java -jar dinodb.jar client
Connected to DinoDB server successfully!
Type 'help' for available commands or 'quit' to exit.

dinodb> put user:1 "John Doe"
[SUCCESS] Key 'user:1' stored successfully

dinodb> get user:1
Value: John Doe

dinodb> contains user:1
Key 'user:1' exists

dinodb> stats
Database statistics retrieved
Database Statistics:
  memtableSize: 1
  memtableMaxSize: 1000
  walEntryCount: 1
  levelSSTableCounts: {L0=0, L1=0, L2=0}

dinodb> quit
[SUCCESS] Goodbye!
```

### Programmatic Client

```java
DatabaseClient client = new DatabaseClient("localhost", 8080);
client.connect();

// Store data
client.put("key1", "value1".getBytes()).get();

// Retrieve data
DatabaseResponse response = client.get("key1").get();
if (response.getResponseType() == DatabaseCommand.ResponseType.FOUND) {
    String value = new String(response.getValue());
    System.out.println("Value: " + value);
}

// Get statistics
DatabaseResponse statsResponse = client.stats().get();
Map<String, Object> stats = statsResponse.getStats();

client.disconnect();
```

## 🔧 Configuration

### Server Configuration

The server uses the same LSM Tree configuration as the embedded version:

```java
LSMConfig config = LSMConfig.builder()
    .memtableMaxSize(1000)
    .memtableMaxAgeMs(300000) // 5 minutes
    .enableTimeBasedFlush(true)
    .maxSSTablesL0(4)
    .maxSSTablesL1(10)
    .maxSSTablesL2(20)
    .enableCompaction(true)
    .compactionIntervalMs(60000) // 1 minute
    .maxCompactionThreads(2)
    .build();
```

### Network Configuration

- **Default Port**: 8080
- **Message Size Limit**: 1MB
- **Protocol**: Length-prefixed binary messages
- **SSL Support**: Optional (configured via ServerUtil)

## 🚀 Performance Features

### Server-Side

- **Asynchronous I/O**: Non-blocking Netty event loop
- **Connection Pooling**: Efficient connection management
- **LSM Tree**: High-performance storage engine
- **Bloom Filters**: Fast key existence checks
- **Compaction**: Background SSTable merging

### Client-Side

- **Async Operations**: Non-blocking client operations
- **Connection Reuse**: Persistent connections
- **Timeout Handling**: 30-second operation timeouts
- **Error Recovery**: Automatic reconnection support

## 📊 Monitoring

### Server Statistics

```bash
dinodb> stats
Database Statistics:
  memtableSize: 150
  memtableMaxSize: 1000
  walEntryCount: 150
  walCurrentOffset: 12345
  timeSinceLastFlush: 45000
  levelSSTableCounts: {L0=2, L1=0, L2=0}
  compactionStats: {...}
  bloomFilterStats: {...}
```

### Health Checks

```bash
dinodb> ping
[SUCCESS] PONG

dinodb> size
Database size: 150
```

## 🔒 Security

### SSL/TLS Support

The server supports optional SSL/TLS encryption:

- Configure SSL certificates via ServerUtil
- Client automatically detects SSL
- Fallback to plain text if SSL not configured

### Input Validation

- Key validation (null checks)
- Value size limits
- Command parameter validation
- Error handling and reporting

## 🛠️ Development

### Adding New Commands

1. Add command type to `DatabaseCommand.CommandType`
2. Add handler method in `DatabaseServerHandler`
3. Add client method in `DatabaseClient`
4. Add CLI support in `DatabaseCLI`

### Protocol Extension

The binary protocol is designed for extensibility:

- Length-prefixed messages
- Type-safe command/response enums
- Backward compatibility support

## 📁 File Structure

```
src/main/java/org/dinodb/
├── protocol/
│   ├── DatabaseCommand.java      # Command protocol
│   └── DatabaseResponse.java     # Response protocol
├── server/
│   ├── DatabaseServer.java       # Main server
│   └── DatabaseServerHandler.java # Command handler
├── client/
│   ├── DatabaseClient.java       # Programmatic client
│   └── DatabaseCLI.java          # Interactive CLI
└── Main.java                     # Entry point
```

## 🎯 Use Cases

### Database Server

- Standalone database server
- Microservice data layer
- Distributed system component
- Development/testing environment

### Client Applications

- Web applications
- Desktop applications
- Command-line tools
- Integration scripts

## 🚀 Next Steps

- **Authentication**: Add user authentication
- **Authorization**: Role-based access control
- **Clustering**: Multi-node database clusters
- **Replication**: Data replication between nodes
- **Monitoring**: Metrics and health endpoints
- **Admin Interface**: Web-based administration

The client-server architecture makes DinoDB a production-ready database system! 🎉
