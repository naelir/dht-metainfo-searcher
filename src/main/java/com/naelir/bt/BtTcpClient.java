package com.naelir.bt;

import java.net.UnknownHostException;
import java.util.concurrent.TimeUnit;

import org.apache.commons.lang3.tuple.Pair;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.naelir.dht.Data;
import com.naelir.dht.Node;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.IoHandlerFactory;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.DefaultThreadFactory;

public class BtTcpClient implements AutoCloseable {
    public static final Logger logger = LogManager.getLogger(BtTcpClient.class);
    private static final DefaultThreadFactory THREAD_FACTORY = new DefaultThreadFactory("bt");
    private static final IoHandlerFactory IO_HANDLER_FACTORY = NioIoHandler.newFactory();
    
    private Data data;

    public BtTcpClient(Data data) {
        this.data = data;
    }

    @Override
    public void close() throws Exception {//
    }

    public void connect(Torrent torrent, Node node) throws InterruptedException, UnknownHostException {
        var group = new MultiThreadIoEventLoopGroup(1, THREAD_FACTORY, IO_HANDLER_FACTORY);
        Bootstrap bootstrap = new Bootstrap();
        bootstrap.group(group)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.SO_KEEPALIVE, false)
                .option(ChannelOption.SO_RCVBUF, 4096)
                .option(ChannelOption.SO_SNDBUF, 4096)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 1000)
                .handler(new ChannelHandlerInitializer(torrent, this.data))
                .connect(node.address(), node.port())
                .addListener(f -> {
                    Pair<String, String> location = data.locationDb.location(node.ip());
                    if (!f.isSuccess()) {
                        // connection refused, timed-out, etc. — no channel to close
                        logger.warn("Connection to {} {}:{} failed: {}", location.getRight(), node.address(), node.port(),
                                f.cause().getMessage());
                        return;
                    } else {
                        logger.debug("Connection to {} {}:{} succeeded", location.getRight(), node.address(), node.port());
                    }
                })
                .channel()
                .closeFuture()
                .addListener(f -> {
                    group.shutdownGracefully(0, 100, TimeUnit.MILLISECONDS);
                });
    }

    static final class ChannelHandlerInitializer extends ChannelInitializer<SocketChannel> {
        private Torrent task;
        private Data data;

        public ChannelHandlerInitializer(Torrent task, Data data) {
            this.task = task;
            this.data = data;
        }

        @Override
        public void initChannel(SocketChannel ch) throws Exception {
            ChannelPipeline pipeline = ch.pipeline();
            pipeline.addLast("idle", new IdleStateHandler(5, 5, 0));
            pipeline.addLast("ich", new IdleChannelHandler());
            pipeline.addLast("he", new HandshakeEncoder());
            pipeline.addLast("hd", new HandshakeDecoder());
            pipeline.addLast("ch", new ClientHandler(this.data.tcpmyself, this.task));
        }
    }

    static final class IdleChannelHandler extends ChannelDuplexHandler {
        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
            if (evt instanceof IdleStateEvent) {
                Channel idleChannel = ctx.channel();
                idleChannel.close().addListener(new ChannelFutureListener() {
                    @Override
                    public void operationComplete(ChannelFuture future) throws Exception {
                        logger.debug("disconnecting connection: {}", future.channel());
                    }
                });
            }
        }
    }
}