package org.dinodb.echo;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import io.netty.handler.ssl.SslContext;
import java.security.cert.CertificateException;
import javax.net.ssl.SSLException;
import org.dinodb.echo.util.ServerUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EchoClient {
  private static final Logger logger = LoggerFactory.getLogger(EchoClient.class);
  static final String HOST = System.getProperty("host", "127.0.0.1");
  static final int PORT = Integer.parseInt(System.getProperty("port", "8007"));
  static final int SIZE = Integer.parseInt(System.getProperty("size", "256"));

  public static void main(String[] args)
      throws CertificateException, SSLException, InterruptedException {
    logger.info("Starting Echo Client");
    SslContext sslCtx = ServerUtil.buildSslContext();
    EventLoopGroup group = new NioEventLoopGroup();

    try {
      Bootstrap b = new Bootstrap();
      b.group(group)
          .channel(NioSocketChannel.class)
          .option(ChannelOption.TCP_NODELAY, true)
          .handler(new LoggingHandler(LogLevel.INFO))
          .handler(
              new ChannelInitializer<SocketChannel>() {
                @Override
                protected void initChannel(SocketChannel socketChannel) throws Exception {
                  ChannelPipeline ch = socketChannel.pipeline();
                  if (sslCtx != null) {
                    ch.addLast(sslCtx.newHandler(socketChannel.alloc(), HOST, PORT));
                  }
                  ch.addLast(new LoggingHandler(LogLevel.INFO));
                  ch.addLast(new EchoClientHandler());
                }
              });

      ChannelFuture f = b.connect(HOST, PORT).sync();
      f.channel().closeFuture().sync();
    } finally {
      group.shutdownGracefully();
    }
  }
}
