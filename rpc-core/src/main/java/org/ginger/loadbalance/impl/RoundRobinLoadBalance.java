package org.ginger.loadbalance.impl;

import org.ginger.loadbalance.LoadBalance;
import org.ginger.message.RpcRequest;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 轮询负载均衡策略实现
 *
 * @author ginger
 */
public class RoundRobinLoadBalance implements LoadBalance {
    private final ConcurrentHashMap<String, AtomicInteger> indexMap = new ConcurrentHashMap<>();

    @Override
    public String selectServiceAddress(List<String> serviceAddresses, RpcRequest rpcRequest) {
        if (serviceAddresses == null || serviceAddresses.isEmpty()) {
            return null;
        }
        if (serviceAddresses.size() == 1) {
            return serviceAddresses.get(0);
        }

        // 以服务名（接口名）为 Key，保证不同服务的轮询独立计数
        String serviceKey = rpcRequest.getInterfaceName();
        AtomicInteger index = indexMap.computeIfAbsent(serviceKey, k -> new AtomicInteger(0));

        // 递增计数并取模（使用 & Integer.MAX_VALUE 过滤负数，防整数溢出变为负数导致取模报错）
        int current = index.getAndIncrement();
        int selectedIndex = (current & Integer.MAX_VALUE) % serviceAddresses.size();

        return serviceAddresses.get(selectedIndex);
    }
}
