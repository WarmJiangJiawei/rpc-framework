package org.ginger.remoting;

import org.ginger.factory.SingletonFactory;
import org.ginger.provider.ServiceProvider;
import org.ginger.provider.impl.ServiceProviderImpl;
import org.ginger.proxy.RpcClientProxy;
import org.ginger.remoting.transport.netty.client.NettyRpcClient;
import org.ginger.remoting.transport.netty.server.NettyRpcServer;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;

/**
 * RPC 端到端联调集成测试用例
 *
 * @author ginger
 */
public class RemotingEndToEndTest {

    private NettyRpcServer server;
    private NettyRpcClient client;
    private HelloService helloService;
    private int port;

    /**
     * 定义一个测试服务接口
     */
    public interface HelloService {
        String hello(String name);
        int add(int a, int b);
        void throwException() throws IllegalArgumentException;
    }

    /**
     * 服务实现类
     */
    public static class HelloServiceImpl implements HelloService {
        @Override
        public String hello(String name) {
            return "Hello " + name;
        }

        @Override
        public int add(int a, int b) {
            return a + b;
        }

        @Override
        public void throwException() throws IllegalArgumentException {
            throw new IllegalArgumentException("Target exception message");
        }
    }

    @Before
    public void setUp() {
        // 动态获取本地闲置端口以规避硬编码冲突
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            port = socket.getLocalPort();
        } catch (java.io.IOException e) {
            throw new RuntimeException("Failed to allocate a free port", e);
        }

        // 1. 启动服务端并发布服务
        server = new NettyRpcServer();
        
        // 发布服务到服务管理器中
        ServiceProvider serviceProvider = SingletonFactory.getSingleton(ServiceProviderImpl.class);
        serviceProvider.publishService(new HelloServiceImpl(), HelloService.class);
        
        // 启动服务端监听端口
        new Thread(() -> server.start(port)).start();

        // 简易等待以防连接发生竞态，保证服务端已绑定好监听
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // 2. 初始化客户端与代理
        client = new NettyRpcClient();
        RpcClientProxy proxy = new RpcClientProxy(client, new InetSocketAddress("127.0.0.1", port));
        helloService = proxy.getProxy(HelloService.class);
    }

    @After
    public void tearDown() {
        // 释放通道资源及 EventLoop 线程组
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.close();
        }
    }

    @Test
    public void testRpcCallSuccess() {
        // 1. 验证常规字符串方法返回
        String result = helloService.hello("ginger");
        Assert.assertEquals("Hello ginger", result);

        // 2. 验证基本类型加法运算返回
        int sum = helloService.add(50, 40);
        Assert.assertEquals(90, sum);
    }

    @Test
    public void testRpcCallThrowException() {
        // 验证服务端方法内发生的业务异常能够成功通过序列化网络传输并在客户端抛出
        try {
            helloService.throwException();
            Assert.fail("Expected exception was not thrown");
        } catch (IllegalArgumentException e) {
            Assert.assertEquals("Target exception message", e.getMessage());
        }
    }
}
