package org.ginger.registry.zk;

import org.apache.curator.framework.CuratorFramework;
import org.ginger.registry.ServiceRegistry;
import org.ginger.registry.zk.util.CuratorUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;

/**
 * 基于 ZooKeeper 的服务注册实现类
 *
 * @author ginger
 */
public class ZkServiceRegistryImpl implements ServiceRegistry {
    private static final Logger log = LoggerFactory.getLogger(ZkServiceRegistryImpl.class);

    @Override
    public void registerService(String serviceName, InetSocketAddress inetSocketAddress) {
        try {
            // 创建临时节点，路径格式：/rpc/org.ginger.HelloService/127.0.0.1:9999
            String servicePath = CuratorUtils.ZK_REGISTER_ROOT_PATH + "/" + serviceName + "/"
                    + inetSocketAddress.getHostString() + ":" + inetSocketAddress.getPort();
            CuratorFramework zkClient = CuratorUtils.getZkClient();
            CuratorUtils.createEphemeralNode(zkClient, servicePath);
            log.info("Registered service [{}] to ZooKeeper at [{}]", serviceName, inetSocketAddress);
        } catch (Exception e) {
            log.warn("Failed to register service [{}] to ZooKeeper (continuing without ZK registration): {}", serviceName, e.getMessage());
        }
    }
}
