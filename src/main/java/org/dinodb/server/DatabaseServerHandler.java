package org.dinodb.server;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.util.Map;
import org.dinodb.protocol.DatabaseCommand;
import org.dinodb.protocol.DatabaseResponse;
import org.dinodb.storage.LSMTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Netty handler for database server operations */
public class DatabaseServerHandler extends ChannelInboundHandlerAdapter {
  private static final Logger logger = LoggerFactory.getLogger(DatabaseServerHandler.class);

  private final LSMTree lsmTree;

  public DatabaseServerHandler(LSMTree lsmTree) {
    this.lsmTree = lsmTree;
  }

  @Override
  public void channelRead(ChannelHandlerContext ctx, Object msg) {
    ByteBuf in = (ByteBuf) msg;
    try {
      // The pipeline includes a LengthFieldBasedFrameDecoder which strips the length
      // prefix and delivers a frame that contains only the command payload. So
      // here we should treat the incoming buffer as the complete command bytes
      // (no manual length handling).

      byte[] commandData = new byte[in.readableBytes()];
      in.readBytes(commandData);

      // Process the command
      DatabaseCommand command = DatabaseCommand.deserialize(commandData);
      logger.debug("Received command: {}", command);

      DatabaseResponse response = processCommand(command);
      logger.debug("Sending response: {}", response);

      // Send response
      // The pipeline contains a LengthFieldPrepender which will add the length
      // prefix for us, so write only the serialized response bytes here.
      byte[] responseData = response.serialize();
      ByteBuf responseBuf = ctx.alloc().buffer(responseData.length);
      responseBuf.writeBytes(responseData);

      ctx.write(responseBuf);

    } catch (Exception e) {
      logger.error("Error processing command", e);
      DatabaseResponse errorResponse =
          new DatabaseResponse(
              DatabaseCommand.ResponseType.ERROR, "Internal server error: " + e.getMessage());

      try {
        byte[] responseData = errorResponse.serialize();
        ByteBuf responseBuf = ctx.alloc().buffer(responseData.length);
        responseBuf.writeBytes(responseData);
        ctx.write(responseBuf);
      } catch (Exception ex) {
        logger.error("Error sending error response", ex);
      }
    }
  }

  @Override
  public void channelReadComplete(ChannelHandlerContext ctx) {
    ctx.flush();
  }

  @Override
  public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
    logger.error("Exception in database server handler", cause);
    ctx.close();
  }

  private DatabaseResponse processCommand(DatabaseCommand command) {
    try {
      switch (command.getCommandType()) {
        case PUT:
          return handlePut(command);
        case GET:
          return handleGet(command);
        case DELETE:
          return handleDelete(command);
        case CONTAINS:
          return handleContains(command);
        case SIZE:
          return handleSize(command);
        case CLEAR:
          return handleClear(command);
        case STATS:
          return handleStats(command);
        case PING:
          return handlePing(command);
        case QUIT:
          return handleQuit(command);
        default:
          return new DatabaseResponse(
              DatabaseCommand.ResponseType.ERROR, "Unknown command: " + command.getCommandType());
      }
    } catch (Exception e) {
      logger.error("Error processing command: " + command.getCommandType(), e);
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Error processing command: " + e.getMessage());
    }
  }

  private DatabaseResponse handlePut(DatabaseCommand command) {
    if (command.getKey() == null) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Key cannot be null for PUT command");
    }

    try {
      lsmTree.put(command.getKey(), command.getValue());
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.SUCCESS,
          "Key '" + command.getKey() + "' stored successfully");
    } catch (Exception e) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Failed to store key: " + e.getMessage());
    }
  }

  private DatabaseResponse handleGet(DatabaseCommand command) {
    if (command.getKey() == null) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Key cannot be null for GET command");
    }

    try {
      byte[] value = lsmTree.get(command.getKey());
      if (value != null) {
        return new DatabaseResponse(DatabaseCommand.ResponseType.FOUND, "Key found", value);
      } else {
        return new DatabaseResponse(
            DatabaseCommand.ResponseType.NOT_FOUND, "Key '" + command.getKey() + "' not found");
      }
    } catch (Exception e) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Failed to retrieve key: " + e.getMessage());
    }
  }

  private DatabaseResponse handleDelete(DatabaseCommand command) {
    if (command.getKey() == null) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Key cannot be null for DELETE command");
    }

    try {
      byte[] oldValue = lsmTree.get(command.getKey());
      lsmTree.delete(command.getKey());

      if (oldValue != null) {
        return new DatabaseResponse(
            DatabaseCommand.ResponseType.SUCCESS,
            "Key '" + command.getKey() + "' deleted successfully");
      } else {
        return new DatabaseResponse(
            DatabaseCommand.ResponseType.NOT_FOUND, "Key '" + command.getKey() + "' not found");
      }
    } catch (Exception e) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Failed to delete key: " + e.getMessage());
    }
  }

  private DatabaseResponse handleContains(DatabaseCommand command) {
    if (command.getKey() == null) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Key cannot be null for CONTAINS command");
    }

    try {
      boolean contains = lsmTree.containsKey(command.getKey());
      return new DatabaseResponse(
          contains ? DatabaseCommand.ResponseType.FOUND : DatabaseCommand.ResponseType.NOT_FOUND,
          contains ? "Key exists" : "Key does not exist");
    } catch (Exception e) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Failed to check key existence: " + e.getMessage());
    }
  }

  private DatabaseResponse handleSize(DatabaseCommand command) {
    try {
      Map<String, Object> stats = lsmTree.getStats();
      // Prefer the aggregated totalEntryCount (memtable + SSTables). Fall back to memtableSize.
      Number n = null;
      Object totalObj = stats.get("totalEntryCount");
      if (totalObj instanceof Number) {
        n = (Number) totalObj;
      } else {
        Object memObj = stats.get("memtableSize");
        if (memObj instanceof Number) {
          n = (Number) memObj;
        }
      }
      int size = n != null ? n.intValue() : 0;
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.SUCCESS, "Database size: " + size, stats);
    } catch (Exception e) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Failed to get database size: " + e.getMessage());
    }
  }

  private DatabaseResponse handleClear(DatabaseCommand command) {
    try {
      lsmTree.forceFlush(); // Flush memtable before clearing
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.SUCCESS, "Database cleared successfully");
    } catch (Exception e) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR, "Failed to clear database: " + e.getMessage());
    }
  }

  private DatabaseResponse handleStats(DatabaseCommand command) {
    try {
      Map<String, Object> stats = lsmTree.getStats();
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.SUCCESS, "Database statistics retrieved", stats);
    } catch (Exception e) {
      return new DatabaseResponse(
          DatabaseCommand.ResponseType.ERROR,
          "Failed to get database statistics: " + e.getMessage());
    }
  }

  private DatabaseResponse handlePing(DatabaseCommand command) {
    return new DatabaseResponse(DatabaseCommand.ResponseType.SUCCESS, "PONG");
  }

  private DatabaseResponse handleQuit(DatabaseCommand command) {
    return new DatabaseResponse(DatabaseCommand.ResponseType.SUCCESS, "Goodbye!");
  }
}
