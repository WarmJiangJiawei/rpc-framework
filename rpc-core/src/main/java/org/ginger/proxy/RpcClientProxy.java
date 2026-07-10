package org.ginger.proxy;

import org.ginger.constants.RpcConstants;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.ginger.message.RpcRequest;
import org.ginger.message.RpcResponse;
import org.ginger.remoting.transport.netty.client.NettyRpcClient;
import org.ginger.registry.ServiceDiscovery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * 客户端 JDK 动态代理类，拦截本地接口调用并转换为网络传输请求
 *
 * @author ginger
 */
public class RpcClientProxy implements InvocationHandler {
    private static final Logger log = LoggerFactory.getLogger(RpcClientProxy.class);

    private final NettyRpcClient nettyRpcClient;
    private final ServiceDiscovery serviceDiscovery;
    private final InetSocketAddress inetSocketAddress;
    private final byte codec;

    public RpcClientProxy(NettyRpcClient nettyRpcClient, InetSocketAddress inetSocketAddress, byte codec) {
        this.nettyRpcClient = nettyRpcClient;
        this.inetSocketAddress = inetSocketAddress;
        this.serviceDiscovery = null;
        this.codec = codec;
    }

    public RpcClientProxy(NettyRpcClient nettyRpcClient, InetSocketAddress inetSocketAddress) {
        this(nettyRpcClient, inetSocketAddress, (byte) 2); // 默认使用 Kryo 序列化
    }

    public RpcClientProxy(NettyRpcClient nettyRpcClient, ServiceDiscovery serviceDiscovery, byte codec) {
        this.nettyRpcClient = nettyRpcClient;
        this.serviceDiscovery = serviceDiscovery;
        this.inetSocketAddress = null;
        this.codec = codec;
    }

    public RpcClientProxy(NettyRpcClient nettyRpcClient, ServiceDiscovery serviceDiscovery) {
        this(nettyRpcClient, serviceDiscovery, (byte) 2); // 默认使用 Kryo 序列化
    }

    /**
     * 获取目标接口的动态代理对象
     */
    @SuppressWarnings("unchecked")
    public <T> T getProxy(Class<T> clazz) {
        return (T) Proxy.newProxyInstance(
                clazz.getClassLoader(),
                new Class<?>[]{clazz},
                this
        );
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // 如果是 Object 类的基础方法（如 toString, hashCode 等），直接执行本地反射而无需发起网络通信
        if (method.getDeclaringClass() == Object.class) {
            return method.invoke(this, args);
        }

        log.info("Invoke proxy method: {}#{}", method.getDeclaringClass().getName(), method.getName());

        // 1. 生成唯一 Request ID (使用 UUID 的 high 64位作为 long 类型 ID)
        long requestId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;

        // 2. 组装 RpcRequest
        RpcRequest rpcRequest = RpcRequest.builder()
                .requestId(String.valueOf(requestId))
                .interfaceName(method.getDeclaringClass().getName())
                .methodName(method.getName())
                .parameters(args != null ? args : new Object[0])
                .paramTypes(method.getParameterTypes())
                .build();

        // 3. 组装 RpcMessage
        RpcMessage.RpcHeader header = RpcMessage.RpcHeader.builder()
                .magicNumber(RpcConstants.MAGIC_NUMBER)
                .version(RpcConstants.VERSION)
                .messageType(RpcMessageType.REQUEST)
                .codec(codec)
                .requestId(requestId)
                .build();

        RpcMessage rpcMessage = RpcMessage.builder()
                .header(header)
                .body(rpcRequest)
                .build();

        // 4. 发送请求，获取目标地址，并阻塞等待网络响应 (设置 10 秒超时检测，防止挂死)
        InetSocketAddress targetAddress = this.inetSocketAddress;
        if (targetAddress == null) {
            targetAddress = serviceDiscovery.lookupService(rpcRequest);
        }
        CompletableFuture<RpcResponse> future = nettyRpcClient.sendRequest(rpcMessage, targetAddress);
        RpcResponse rpcResponse = future.get(10, TimeUnit.SECONDS);

        // 5. 校验并处理响应结果
        if (rpcResponse == null) {
            throw new RuntimeException("RPC service call timeout or got null response!");
        }

        if (rpcResponse.getStatusCode() != 200) {
            log.error("RPC service call failed, response message: {}", rpcResponse.getMessage());
            // 如果服务端传回了具体的异常对象，直接在客户端重新抛出该原始异常
            if (rpcResponse.getData() instanceof Throwable) {
                throw (Throwable) rpcResponse.getData();
            }
            throw new RuntimeException(rpcResponse.getMessage());
        }

        return rpcResponse.getData();
    }
}
