package org.ginger.registry.zk;

import org.apache.curator.framework.CuratorFramework;
import org.ginger.factory.SingletonFactory;
import org.ginger.loadbalance.LoadBalance;
import org.ginger.loadbalance.impl.RandomLoadBalance;
import org.ginger.message.RpcRequest;
import org.ginger.registry.ServiceDiscovery;
import org.ginger.registry.zk.util.CuratorUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.List;

/**
 * 基于 ZooKeeper 的服务发现实现类
 *
 * @author ginger
 */
public class ZkServiceDiscoveryImpl implements ServiceDiscovery {
    private static final Logger log = LoggerFactory.getLogger(ZkServiceDiscoveryImpl.class);

    private final LoadBalance loadBalance;

    public ZkServiceDiscoveryImpl() {
        this.loadBalance = SingletonFactory.getSingleton(RandomLoadBalance.class);
    }

    @Override
    public InetSocketAddress lookupService(RpcRequest rpcRequest) {
        String serviceName = rpcRequest.getInterfaceName();
        CuratorFramework zkClient = CuratorUtils.getZkClient();
        List<String> serviceAddresses = CuratorUtils.getChildrenNodes(zkClient, serviceName);
        if (serviceAddresses == null || serviceAddresses.isEmpty()) {
            log.error("No service provider available for service: [{}]", serviceName);
            throw new RuntimeException("No service provider available for service: " + serviceName);
        }

        // 使用负载均衡算法选择一个服务实例地址
        String targetAddress = loadBalance.selectServiceAddress(serviceAddresses, rpcRequest);
        log.info("Discovered service [{}] target address is: [{}]", serviceName, targetAddress);
        
        String[] socketAddressArray = targetAddress.split(":");
        String host = socketAddressArray[0];
        int port = Integer.parseInt(socketAddressArray[1]);
        return new InetSocketAddress(host, port);
    }
}
