package org.dinodb.server;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import io.netty.handler.ssl.SslContext;
import org.dinodb.echo.util.ServerUtil;
import org.dinodb.storage.LSMConfig;
import org.dinodb.storage.LSMTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Netty-based database server */
public class DatabaseServer {
  private static final Logger logger = LoggerFactory.getLogger(DatabaseServer.class);
  static final int PORT = Integer.parseInt(System.getProperty("port", "8080"));

  private final String dataDir;
  private final LSMConfig config;
  private LSMTree lsmTree;
  private EventLoopGroup bossGroup;
  private EventLoopGroup workerGroup;
  private Channel serverChannel;

  public DatabaseServer(String dataDir, LSMConfig config) {
    this.dataDir = dataDir;
    this.config = config;
  }

  public void start() throws Exception {
    logger.info("Starting DinoDB Server on port {}", PORT);

    // Initialize LSM Tree
    initializeLSMTree();

    // Configure SSL
    final SslContext sslCtx = ServerUtil.buildSslContext();

    // Configure the server
    bossGroup = new NioEventLoopGroup(1);
    workerGroup = new NioEventLoopGroup();

    try {
      ServerBootstrap b = new ServerBootstrap();
      b.group(bossGroup, workerGroup)
          .channel(NioServerSocketChannel.class)
          .option(ChannelOption.SO_BACKLOG, 100)
          .handler(new LoggingHandler(LogLevel.INFO))
          .childHandler(
              new ChannelInitializer<SocketChannel>() {
                @Override
                protected void initChannel(SocketChannel ch) throws Exception {
                  ChannelPipeline p = ch.pipeline();

                  // Add SSL handler if SSL is enabled
                  if (sslCtx != null) {
                    p.addLast(sslCtx.newHandler(ch.alloc()));
                  }

                  // Add length field decoder/encoder for message framing
                  p.addLast(
                      new LengthFieldBasedFrameDecoder(
                          1024 * 1024, 0, 4, 0, 4)); // Max 1MB messages
                  p.addLast(new LengthFieldPrepender(4));

                  // Add our database handler
                  p.addLast(new DatabaseServerHandler(lsmTree));
                }
              });

      // Start the server
      ChannelFuture f = b.bind(PORT).sync();
      serverChannel = f.channel();

      logger.info("DinoDB Server started successfully on port {}", PORT);
      logger.info("Database directory: {}", dataDir);
      logger.info("LSM Tree configuration: {}", config);

      // Wait until the server socket is closed
      f.channel().closeFuture().sync();

    } finally {
      shutdown();
    }
  }

  public void stop() {
    if (serverChannel != null) {
      serverChannel.close();
    }
    shutdown();
  }

  private void shutdown() {
    try {
      // Shutdown LSM Tree
      if (lsmTree != null) {
        lsmTree.close();
        logger.info("LSM Tree closed");
      }

      // Shutdown Netty
      if (workerGroup != null) {
        workerGroup.shutdownGracefully();
      }
      if (bossGroup != null) {
        bossGroup.shutdownGracefully();
      }

      logger.info("Database server shutdown complete");

    } catch (Exception e) {
      logger.error("Error during shutdown", e);
    }
  }

  private void initializeLSMTree() throws Exception {
    logger.info("Initializing LSM Tree...");

    lsmTree = new LSMTree(dataDir, config);
    lsmTree.loadExistingSSTables();

    logger.info("LSM Tree initialized successfully");
    logger.info("Database statistics: {}", lsmTree.getStats());
  }

  public LSMTree getLSMTree() {
    return lsmTree;
  }

  public static void main(String[] args) throws Exception {
    // Default configuration
    String dataDir = System.getProperty("dataDir", "data");

    LSMConfig config =
        LSMConfig.builder()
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

    // Override with command line arguments
    if (args.length > 0) {
      dataDir = args[0];
    }
    if (args.length > 1) {
      int port = Integer.parseInt(args[1]);
      System.setProperty("port", String.valueOf(port));
    }

    DatabaseServer server = new DatabaseServer(dataDir, config);

    // Add shutdown hook
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  logger.info("Shutdown hook triggered");
                  server.stop();
                }));

    // Start the server
    server.start();
  }
}
