package org.ginger.remoting.transport.netty.client;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.ginger.factory.SingletonFactory;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.ginger.message.RpcResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Netty 客户端数据入站事件处理器
 *
 * @author ginger
 */
public class NettyRpcClientHandler extends SimpleChannelInboundHandler<RpcMessage> {
    private static final Logger log = LoggerFactory.getLogger(NettyRpcClientHandler.class);

    private final UnprocessedRequests unprocessedRequests;

    public NettyRpcClientHandler() {
        this.unprocessedRequests = SingletonFactory.getSingleton(UnprocessedRequests.class);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, RpcMessage msg) {
        log.debug("Client received message from server: {}", msg);
        byte messageType = msg.getHeader().getMessageType();

        if (messageType == RpcMessageType.RESPONSE) {
            RpcResponse rpcResponse = (RpcResponse) msg.getBody();
            log.info("\n" +
                    "┌──────────────────────────────────────────────────────────┐\n" +
                    "│  [RPC RESPONSE RECEIVED]                                 │\n" +
                    "├──────────────────────────────────────────────────────────┤\n" +
                    "│ Request ID   : {}\n" +
                    "│ Status Code  : {}\n" +
                    "│ Message      : {}\n" +
                    "│ Data/Result  : {}\n" +
                    "└──────────────────────────────────────────────────────────┘",
                    rpcResponse.getRequestId(),
                    rpcResponse.getStatusCode(),
                    rpcResponse.getMessage(),
                    rpcResponse.getData()
            );
            // 收到业务响应，唤醒对应的异步请求线程
            unprocessedRequests.complete(rpcResponse);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("Client caught exception in pipeline", cause);
        ctx.close();
    }
}
