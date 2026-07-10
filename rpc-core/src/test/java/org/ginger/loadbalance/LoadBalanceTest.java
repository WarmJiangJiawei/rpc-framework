package org.ginger.loadbalance;

import org.ginger.loadbalance.impl.ConsistentHashLoadBalance;
import org.ginger.loadbalance.impl.RandomLoadBalance;
import org.ginger.loadbalance.impl.RoundRobinLoadBalance;
import org.ginger.message.RpcRequest;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * 负载均衡策略算法测试
 *
 * @author ginger
 */
public class LoadBalanceTest {

    private List<String> addresses;
    private RpcRequest request;

    @Before
    public void setUp() {
        addresses = Arrays.asList("127.0.0.1:8081", "127.0.0.1:8082", "127.0.0.1:8083");
        request = RpcRequest.builder()
                .interfaceName("org.ginger.test.DemoService")
                .methodName("sayHello")
                .parameters(new Object[]{"ginger"})
                .build();
    }

    @Test
    public void testRandomLoadBalance() {
        LoadBalance loadBalance = new RandomLoadBalance();
        for (int i = 0; i < 20; i++) {
            String selected = loadBalance.selectServiceAddress(addresses, request);
            Assert.assertNotNull(selected);
            Assert.assertTrue(addresses.contains(selected));
        }
    }

    @Test
    public void testRoundRobinLoadBalance() {
        LoadBalance loadBalance = new RoundRobinLoadBalance();

        // 验证轮询的顺序性
        String first = loadBalance.selectServiceAddress(addresses, request);
        String second = loadBalance.selectServiceAddress(addresses, request);
        String third = loadBalance.selectServiceAddress(addresses, request);
        String fourth = loadBalance.selectServiceAddress(addresses, request);

        Assert.assertTrue(addresses.contains(first));
        Assert.assertTrue(addresses.contains(second));
        Assert.assertTrue(addresses.contains(third));

        // 第四个应当绕回与第一个相同
        Assert.assertEquals(first, fourth);
        
        // 且前三个不应相同（如果列表大小是 3）
        Assert.assertNotEquals(first, second);
        Assert.assertNotEquals(second, third);
    }

    @Test
    public void testConsistentHashLoadBalance() {
        LoadBalance loadBalance = new ConsistentHashLoadBalance();

        // 同一请求参数调用一致性哈希，结果应当绝对一致
        String selected1 = loadBalance.selectServiceAddress(addresses, request);
        String selected2 = loadBalance.selectServiceAddress(addresses, request);
        Assert.assertEquals(selected1, selected2);

        // 使用不同的请求参数，测试是否有可能哈希分配到不同的节点（提供基本分布检验）
        RpcRequest request2 = RpcRequest.builder()
                .interfaceName("org.ginger.test.DemoService")
                .methodName("sayHello")
                .parameters(new Object[]{"another-ginger-param-with-different-hash-value-12345"})
                .build();

        String selectedAlternative = loadBalance.selectServiceAddress(addresses, request2);
        Assert.assertNotNull(selectedAlternative);
        Assert.assertTrue(addresses.contains(selectedAlternative));
        
        // 重复调用 request2 也应当保持一致性
        String selectedAlternative2 = loadBalance.selectServiceAddress(addresses, request2);
        Assert.assertEquals(selectedAlternative, selectedAlternative2);

        // 模拟节点变化：当有一台服务器宕机，哈希环应该会进行更新和重新分配
        List<String> newAddresses = Arrays.asList("127.0.0.1:8081", "127.0.0.1:8083");
        String afterCrashSelected = loadBalance.selectServiceAddress(newAddresses, request);
        Assert.assertNotNull(afterCrashSelected);
        Assert.assertTrue(newAddresses.contains(afterCrashSelected));
    }
}
