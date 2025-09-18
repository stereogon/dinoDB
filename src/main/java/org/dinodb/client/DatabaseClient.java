package org.dinodb.client;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.ssl.SslContext;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.dinodb.echo.util.ServerUtil;
import org.dinodb.protocol.DatabaseCommand;
import org.dinodb.protocol.DatabaseResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Database client for connecting to DinoDB server */
public class DatabaseClient {
  private static final Logger logger = LoggerFactory.getLogger(DatabaseClient.class);

  private final String host;
  private final int port;
  private EventLoopGroup group;
  private Channel channel;
  private DatabaseClientHandler handler;

  public DatabaseClient(String host, int port) {
    this.host = host;
    this.port = port;
  }

  public void connect() throws Exception {
    logger.info("Connecting to DinoDB server at {}:{}", host, port);

    group = new NioEventLoopGroup();

    try {
      Bootstrap b = new Bootstrap();
      b.group(group)
          .channel(NioSocketChannel.class)
          .option(ChannelOption.TCP_NODELAY, true)
          .handler(
              new ChannelInitializer<SocketChannel>() {
                @Override
                protected void initChannel(SocketChannel ch) throws Exception {
                  ChannelPipeline p = ch.pipeline();

                  // Add SSL handler if SSL is enabled
                  SslContext sslCtx = ServerUtil.buildSslContext();
                  if (sslCtx != null) {
                    p.addLast(sslCtx.newHandler(ch.alloc(), host, port));
                  }

                  // Add length field decoder/encoder for message framing
                  p.addLast(
                      new LengthFieldBasedFrameDecoder(
                          1024 * 1024, 0, 4, 0, 4)); // Max 1MB messages
                  p.addLast(new LengthFieldPrepender(4));

                  // Add our client handler
                  handler = new DatabaseClientHandler();
                  p.addLast(handler);
                }
              });

      // Start the client
      ChannelFuture f = b.connect(host, port).sync();
      channel = f.channel();

      logger.info("Connected to DinoDB server successfully");

    } catch (Exception e) {
      logger.error("Failed to connect to server", e);
      group.shutdownGracefully();
      throw e;
    }
  }

  public void disconnect() {
    if (channel != null) {
      channel.close();
    }
    if (group != null) {
      group.shutdownGracefully();
    }
    logger.info("Disconnected from DinoDB server");
  }

  public CompletableFuture<DatabaseResponse> put(String key, byte[] value) {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.PUT, key, value);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> get(String key) {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.GET, key);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> delete(String key) {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.DELETE, key);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> contains(String key) {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.CONTAINS, key);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> size() {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.SIZE);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> clear() {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.CLEAR);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> stats() {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.STATS);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> ping() {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.PING);
    return sendCommand(command);
  }

  public CompletableFuture<DatabaseResponse> quit() {
    DatabaseCommand command = new DatabaseCommand(DatabaseCommand.CommandType.QUIT);
    return sendCommand(command);
  }

  private CompletableFuture<DatabaseResponse> sendCommand(DatabaseCommand command) {
    if (channel == null || !channel.isActive()) {
      return CompletableFuture.failedFuture(new IllegalStateException("Not connected to server"));
    }

    try {
      byte[] commandData = command.serialize();
      // The pipeline includes LengthFieldPrepender which will add the 4-byte
      // length prefix for us, so write only the raw command bytes here.
      ByteBuf commandBuf = channel.alloc().buffer(commandData.length);
      commandBuf.writeBytes(commandData);

      CompletableFuture<DatabaseResponse> future = handler.getResponseFuture();
      channel.writeAndFlush(commandBuf);

      return future.orTimeout(30, TimeUnit.SECONDS);

    } catch (Exception e) {
      return CompletableFuture.failedFuture(e);
    }
  }

  private static class DatabaseClientHandler extends ChannelInboundHandlerAdapter {
    private CompletableFuture<DatabaseResponse> responseFuture;

    public CompletableFuture<DatabaseResponse> getResponseFuture() {
      responseFuture = new CompletableFuture<>();
      return responseFuture;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
      ByteBuf in = (ByteBuf) msg;
      try {
        // Read the response data
        byte[] responseData = new byte[in.readableBytes()];
        in.readBytes(responseData);

        // Deserialize the response
        DatabaseResponse response = DatabaseResponse.deserialize(responseData);
        logger.debug("Received response: {}", response);

        // Complete the future
        if (responseFuture != null) {
          responseFuture.complete(response);
        }

      } catch (Exception e) {
        logger.error("Error processing response", e);
        if (responseFuture != null) {
          responseFuture.completeExceptionally(e);
        }
      }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
      logger.error("Exception in database client handler", cause);
      if (responseFuture != null) {
        responseFuture.completeExceptionally(cause);
      }
      ctx.close();
    }
  }
}
