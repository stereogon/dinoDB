package org.dinodb.echo;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class EchoClientHandler extends ChannelInboundHandlerAdapter {
  private Scanner scanner;
  private volatile boolean doRead = true;

  public EchoClientHandler() {
    scanner = new Scanner(System.in);
  }

  @Override
  public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
    ByteBuf in = (ByteBuf) msg;
    byte[] bytes = new byte[in.readableBytes()];
    in.readBytes(bytes);
    String message = new String(bytes, StandardCharsets.UTF_8);
    System.out.println(String.format("Server Message: %s", message));
  }

  @Override
  public void channelActive(ChannelHandlerContext ctx) throws Exception {
    Thread readThread =
        new Thread(
            () -> {
              while (doRead) {
                String message = scanner.nextLine();
                ctx.writeAndFlush(Unpooled.wrappedBuffer(message.getBytes()));
              }

              System.out.println("Read Thread Stopped");
            });

    readThread.start();
  }

  @Override
  public void channelInactive(ChannelHandlerContext ctx) throws Exception {
    super.channelInactive(ctx);
    doRead = false;
    ctx.close();
  }

  @Override
  public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
    cause.printStackTrace();
    doRead = false;
    ctx.close();
  }
}
