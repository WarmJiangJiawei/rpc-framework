package org.ginger.registry;

import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.test.TestingServer;
import org.ginger.factory.SingletonFactory;
import org.ginger.message.RpcRequest;
import org.ginger.registry.zk.ZkServiceDiscoveryImpl;
import org.ginger.registry.zk.ZkServiceRegistryImpl;
import org.ginger.registry.zk.util.CuratorUtils;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.util.List;

/**
 * Zookeeper 服务注册与发现单元测试类
 *
 * @author ginger
 */
public class ZkRegistryAndDiscoveryTest {

    private TestingServer zkTestServer;
    private CuratorFramework zkClient;
    private ServiceRegistry serviceRegistry;
    private ServiceDiscovery serviceDiscovery;

    @Before
    public void setUp() throws Exception {
        // 1. 启动 Curator 内嵌的 ZooKeeper 模拟测试服务器 (使用空闲随机端口)
        zkTestServer = new TestingServer();
        CuratorUtils.setZookeeperAddress(zkTestServer.getConnectString());
        
        // 2. 初始化 CuratorUtils 对应的连接客户端
        zkClient = CuratorUtils.getZkClient();

        serviceRegistry = SingletonFactory.getSingleton(ZkServiceRegistryImpl.class);
        serviceDiscovery = SingletonFactory.getSingleton(ZkServiceDiscoveryImpl.class);
    }

    @After
    public void tearDown() throws Exception {
        if (zkClient != null) {
            // 清理连接
            zkClient.close();
        }
        if (zkTestServer != null) {
            zkTestServer.stop();
        }
    }

    @Test
    public void testRegistryAndDiscoverySuccess() {
        String serviceName = "org.ginger.test.DemoService";
        InetSocketAddress originalAddress = new InetSocketAddress("127.0.0.1", 8081);

        // 1. 注册服务
        serviceRegistry.registerService(serviceName, originalAddress);

        // 2. 服务发现获取地址
        InetSocketAddress discoveredAddress = serviceDiscovery.lookupService(
                RpcRequest.builder().interfaceName(serviceName).build());
        Assert.assertNotNull(discoveredAddress);
        Assert.assertEquals(originalAddress.getHostString(), discoveredAddress.getHostString());
        Assert.assertEquals(originalAddress.getPort(), discoveredAddress.getPort());
    }

    @Test
    public void testDiscoveryWatcherAndLoadBalance() throws Exception {
        String serviceName = "org.ginger.test.ClusterService";
        InetSocketAddress address1 = new InetSocketAddress("127.0.0.1", 8081);
        InetSocketAddress address2 = new InetSocketAddress("127.0.0.1", 8082);

        // 1. 注册第一个节点
        serviceRegistry.registerService(serviceName, address1);
        
        // 2. 发现服务并检查子节点数量
        List<String> childrenBefore = CuratorUtils.getChildrenNodes(zkClient, serviceName);
        Assert.assertEquals(1, childrenBefore.size());
        Assert.assertEquals("127.0.0.1:8081", childrenBefore.get(0));

        // 3. 注册第二个节点，测试 Watcher 是否自动同步刷新缓存
        serviceRegistry.registerService(serviceName, address2);
        
        // 等待 Watcher 事件触发并完成缓存更新
        Thread.sleep(100);

        List<String> childrenAfter = CuratorUtils.getChildrenNodes(zkClient, serviceName);
        Assert.assertEquals(2, childrenAfter.size());
        Assert.assertTrue(childrenAfter.contains("127.0.0.1:8081"));
        Assert.assertTrue(childrenAfter.contains("127.0.0.1:8082"));

        // 4. 循环调用 lookupService，测试负载均衡获取，应当只能拿到 8081 或 8082 之一
        for (int i = 0; i < 10; i++) {
            InetSocketAddress target = serviceDiscovery.lookupService(
                    RpcRequest.builder().interfaceName(serviceName).build());
            Assert.assertNotNull(target);
            Assert.assertTrue(target.getPort() == 8081 || target.getPort() == 8082);
        }
    }
}
