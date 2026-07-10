package org.ginger.remoting.transport.netty.server;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.ginger.constants.RpcConstants;
import org.ginger.factory.SingletonFactory;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.ginger.message.RpcRequest;
import org.ginger.message.RpcResponse;
import org.ginger.provider.ServiceProvider;
import org.ginger.provider.impl.ServiceProviderImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.*;

/**
 * Netty 服务端数据入站事件处理器
 * 采用自定义业务线程池处理真实的反射业务调用，避免阻塞 EventLoop 线程
 *
 * @author ginger
 */
public class NettyRpcServerHandler extends SimpleChannelInboundHandler<RpcMessage> {
    private static final Logger log = LoggerFactory.getLogger(NettyRpcServerHandler.class);

    private final ServiceProvider serviceProvider;
    
    /**
     * 服务端反射执行的业务线程池
     */
    private static final ExecutorService BUSINESS_THREAD_POOL;

    static {
        BUSINESS_THREAD_POOL = new ThreadPoolExecutor(
                10,
                100,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1000),
                r -> new Thread(r, "rpc-server-business-pool-" + r.hashCode()),
                new ThreadPoolExecutor.AbortPolicy()
        );
    }

    public NettyRpcServerHandler() {
        this.serviceProvider = SingletonFactory.getSingleton(ServiceProviderImpl.class);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, RpcMessage msg) {
        byte messageType = msg.getHeader().getMessageType();
        if (messageType == RpcMessageType.REQUEST) {
            log.debug("Server received request: {}", msg);
            RpcRequest rpcRequest = (RpcRequest) msg.getBody();
            log.info("\n" +
                    "┌──────────────────────────────────────────────────────────┐\n" +
                    "│  [RPC REQUEST RECEIVED]                                  │\n" +
                    "├──────────────────────────────────────────────────────────┤\n" +
                    "│ Request ID   : {}\n" +
                    "│ Interface    : {}\n" +
                    "│ Method       : {}\n" +
                    "│ Parameters   : {}\n" +
                    "│ ParameterType: {}\n" +
                    "└──────────────────────────────────────────────────────────┘",
                    rpcRequest.getRequestId(),
                    rpcRequest.getInterfaceName(),
                    rpcRequest.getMethodName(),
                    java.util.Arrays.toString(rpcRequest.getParameters()),
                    java.util.Arrays.toString(rpcRequest.getParamTypes())
            );

            // 提交给业务线程池异步反射调用，不阻塞 Netty 的 I/O 线程
            BUSINESS_THREAD_POOL.execute(() -> {
                Object result;
                Throwable exception = null;
                try {
                    // 查找服务并执行反射调用
                    Object service = serviceProvider.getService(rpcRequest.getInterfaceName());
                    Method method = service.getClass().getMethod(rpcRequest.getMethodName(), rpcRequest.getParamTypes());
                    result = method.invoke(service, rpcRequest.getParameters());
                } catch (InvocationTargetException e) {
                    exception = e.getTargetException(); // 捕获实际业务方法抛出的原始异常
                    result = null;
                } catch (Exception e) {
                    exception = e;
                    result = null;
                }

                // 组装 RpcResponse
                RpcResponse rpcResponse = RpcResponse.builder()
                        .requestId(rpcRequest.getRequestId())
                        .build();

                if (exception != null) {
                    rpcResponse.setStatusCode(500);
                    rpcResponse.setMessage("Server execute failed: " + exception.getMessage());
                    rpcResponse.setData(exception);
                } else {
                    rpcResponse.setStatusCode(200);
                    rpcResponse.setMessage("Success");
                    rpcResponse.setData(result);
                }

                // 组装返回 of RpcMessage 帧，保持与请求一致的序列化 Codec 算法
                RpcMessage.RpcHeader responseHeader = RpcMessage.RpcHeader.builder()
                        .magicNumber(RpcConstants.MAGIC_NUMBER)
                        .version(RpcConstants.VERSION)
                        .messageType(RpcMessageType.RESPONSE)
                        .codec(msg.getHeader().getCodec())
                        .requestId(msg.getHeader().getRequestId())
                        .build();

                RpcMessage responseMessage = RpcMessage.builder()
                        .header(responseHeader)
                        .body(rpcResponse)
                        .build();

                log.info("\n" +
                        "┌──────────────────────────────────────────────────────────┐\n" +
                        "│  [RPC RESPONSE SENT]                                     │\n" +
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

                // 写回客户端，若写入失败则关闭连接
                ctx.writeAndFlush(responseMessage).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
            });
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("Server caught exception in pipeline", cause);
        ctx.close();
    }
}
