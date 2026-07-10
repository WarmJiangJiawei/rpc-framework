package org.ginger.remoting;

import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.test.TestingServer;
import org.ginger.factory.SingletonFactory;
import org.ginger.proxy.RpcClientProxy;
import org.ginger.registry.ServiceDiscovery;
import org.ginger.registry.zk.ZkServiceDiscoveryImpl;
import org.ginger.registry.zk.util.CuratorUtils;
import org.ginger.remoting.transport.netty.client.NettyRpcClient;
import org.ginger.remoting.transport.netty.server.NettyRpcServer;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;

/**
 * 基于 ZooKeeper 服务注册发现的 RPC 端到端集成测试用例
 *
 * @author ginger
 */
public class ZkRemotingEndToEndTest {

    private TestingServer zkTestServer;
    private CuratorFramework zkClient;
    private NettyRpcServer server;
    private NettyRpcClient client;
    private HelloService helloService;
    private int port;

    public interface HelloService {
        String hello(String name);
        int add(int a, int b);
        void throwException() throws IllegalArgumentException;
    }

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
            throw new IllegalArgumentException("Zk test target exception");
        }
    }

    @Before
    public void setUp() throws Exception {
        // 1. 启动 ZooKeeper 内嵌测试服务器 (使用空闲随机端口)
        zkTestServer = new TestingServer();
        CuratorUtils.setZookeeperAddress(zkTestServer.getConnectString());
        zkClient = CuratorUtils.getZkClient();

        // 动态获取本地闲置端口以规避端口占用冲突
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            port = socket.getLocalPort();
        }

        // 2. 实例化并启动 Netty 服务端，注册业务接口
        server = new NettyRpcServer("127.0.0.1");
        server.registerService(new HelloServiceImpl(), HelloService.class, port);

        // 启动服务端开始监听
        new Thread(() -> server.start(port)).start();

        // 线程短暂睡眠，以确保服务端完成端口绑定及 ZooKeeper 节点注册
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // 3. 初始化 Netty 客户端，并传入动态服务发现类
        client = new NettyRpcClient();
        ServiceDiscovery serviceDiscovery = SingletonFactory.getSingleton(ZkServiceDiscoveryImpl.class);
        RpcClientProxy proxy = new RpcClientProxy(client, serviceDiscovery);
        helloService = proxy.getProxy(HelloService.class);
    }

    @After
    public void tearDown() throws Exception {
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.close();
        }
        if (zkClient != null) {
            zkClient.close();
        }
        if (zkTestServer != null) {
            zkTestServer.stop();
        }
    }

    @Test
    public void testRpcCallSuccess() {
        // 1. 验证常规字符串方法返回
        String result = helloService.hello("zk-ginger");
        Assert.assertEquals("Hello zk-ginger", result);

        // 2. 验证基本类型加法运算返回
        int sum = helloService.add(100, 200);
        Assert.assertEquals(300, sum);
    }

    @Test
    public void testRpcCallThrowException() {
        // 3. 验证业务异常从服务端序列化传回客户端重新抛出
        try {
            helloService.throwException();
            Assert.fail("Expected exception was not thrown");
        } catch (IllegalArgumentException e) {
            Assert.assertEquals("Zk test target exception", e.getMessage());
        }
    }
}
