package org.ginger.loadbalance.impl;

import org.ginger.loadbalance.LoadBalance;
import org.ginger.message.RpcRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一致性哈希负载均衡策略实现
 *
 * @author ginger
 */
public class ConsistentHashLoadBalance implements LoadBalance {
    private final ConcurrentHashMap<String, ConsistentHashSelector> selectors = new ConcurrentHashMap<>();

    @Override
    public String selectServiceAddress(List<String> serviceAddresses, RpcRequest rpcRequest) {
        if (serviceAddresses == null || serviceAddresses.isEmpty()) {
            return null;
        }
        if (serviceAddresses.size() == 1) {
            return serviceAddresses.get(0);
        }

        String serviceKey = rpcRequest.getInterfaceName();
        // 使用服务地址列表的哈希值作为版本控制标识，以便检测后端节点的变化并重建哈希环
        int listHashCode = serviceAddresses.hashCode();

        ConsistentHashSelector selector = selectors.get(serviceKey);
        if (selector == null || selector.hashCode != listHashCode) {
            selector = new ConsistentHashSelector(serviceAddresses, 160, listHashCode);
            selectors.put(serviceKey, selector);
        }

        // 以请求参数作为哈希计算路由键
        String rpcParams = Arrays.toString(rpcRequest.getParameters());
        return selector.select(rpcParams);
    }

    private static class ConsistentHashSelector {
        private final TreeMap<Long, String> virtualNodes;
        private final int hashCode;

        ConsistentHashSelector(List<String> serviceAddresses, int replicaNumber, int hashCode) {
            this.virtualNodes = new TreeMap<>();
            this.hashCode = hashCode;

            for (String address : serviceAddresses) {
                // 每轮生成 4 个虚拟节点，所以迭代 replicaNumber / 4 次
                for (int i = 0; i < replicaNumber / 4; i++) {
                    byte[] digest = md5(address + "&&VN" + i);
                    for (int h = 0; h < 4; h++) {
                        long hash = hash(digest, h);
                        virtualNodes.put(hash, address);
                    }
                }
            }
        }

        public String select(String routingKey) {
            byte[] digest = md5(routingKey);
            return selectForKey(hash(digest, 0));
        }

        private String selectForKey(long hash) {
            // 在哈希环上顺时针查找第一个大于或等于该 hash 的虚拟节点
            java.util.Map.Entry<Long, String> entry = virtualNodes.ceilingEntry(hash);
            if (entry == null) {
                // 若未找到，则环形绕回头部返回第一个节点
                entry = virtualNodes.firstEntry();
            }
            return entry.getValue();
        }

        private byte[] md5(String key) {
            try {
                MessageDigest md = MessageDigest.getInstance("MD5");
                return md.digest(key.getBytes(StandardCharsets.UTF_8));
            } catch (NoSuchAlgorithmException e) {
                throw new RuntimeException("MD5 digest failed", e);
            }
        }

        private long hash(byte[] digest, int number) {
            return (((long) (digest[3 + number * 4] & 0xFF) << 24)
                    | ((long) (digest[2 + number * 4] & 0xFF) << 16)
                    | ((long) (digest[1 + number * 4] & 0xFF) << 8)
                    | (digest[number * 4] & 0xFF))
                    & 0xFFFFFFFFL;
        }
    }
}
