package org.ginger.loadbalance.impl;

import org.ginger.loadbalance.LoadBalance;

import org.ginger.message.RpcRequest;

import java.util.List;
import java.util.Random;

/**
 * 随机负载均衡策略实现
 *
 * @author ginger
 */
public class RandomLoadBalance implements LoadBalance {
    private final Random random = new Random();

    @Override
    public String selectServiceAddress(List<String> serviceAddresses, RpcRequest rpcRequest) {
        if (serviceAddresses == null || serviceAddresses.isEmpty()) {
            return null;
        }
        if (serviceAddresses.size() == 1) {
            return serviceAddresses.get(0);
        }
        return serviceAddresses.get(random.nextInt(serviceAddresses.size()));
    }
}
