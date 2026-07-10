package org.ginger.registry.zk.util;

import org.apache.curator.RetryPolicy;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.framework.imps.CuratorFrameworkState;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.apache.zookeeper.CreateMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ZooKeeper 客户端管理及辅助类 (基于 Apache Curator)
 *
 * @author ginger
 */
public class CuratorUtils {
    private static final Logger log = LoggerFactory.getLogger(CuratorUtils.class);

    private static final int BASE_SLEEP_TIME_MS = 1000;
    private static final int MAX_RETRIES = 3;
    private static final String DEFAULT_ZOOKEEPER_ADDRESS = "127.0.0.1:2181";
    private static String zookeeperAddress = DEFAULT_ZOOKEEPER_ADDRESS;
    
    /**
     * 注册中心根节点
     */
    public static final String ZK_REGISTER_ROOT_PATH = "/rpc";

    /**
     * 本地缓存已发现的各个服务地址列表，Key: 服务接口全名, Value: 子节点地址列表
     */
    private static final Map<String, List<String>> SERVICE_ADDRESS_MAP = new ConcurrentHashMap<>();
    
    /**
     * 本地缓存当前节点向 ZK 注册的路径
     */
    private static final Set<String> REGISTERED_PATH_SET = ConcurrentHashMap.newKeySet();
    private static CuratorFramework zkClient;

    private CuratorUtils() {}

    /**
     * 动态设置 Zookeeper 连线地址并重置底层客户端连接
     */
    public static void setZookeeperAddress(String address) {
        zookeeperAddress = address;
        synchronized (CuratorUtils.class) {
            if (zkClient != null) {
                try {
                    zkClient.close();
                } catch (Exception ignored) {}
                zkClient = null;
            }
        }
    }

    /**
     * 获取 ZooKeeper 连接客户端实例
     */
    public static CuratorFramework getZkClient() {
        return getZkClient(zookeeperAddress);
    }

    /**
     * 获取 ZooKeeper 连接客户端实例 (支持指定地址)
     */
    public static CuratorFramework getZkClient(String zookeeperAddress) {
        if (zkClient != null && zkClient.getState() == CuratorFrameworkState.STARTED) {
            return zkClient;
        }
        // 在尝试连接 Curator 之前，先利用轻量级 Socket 连接测试 ZooKeeper 是否在线
        if (!isZookeeperOnline(zookeeperAddress)) {
            log.warn("ZooKeeper is offline at [{}]. Skipping registry initialization, running in standalone local mode.", zookeeperAddress);
            return null;
        }
        synchronized (CuratorUtils.class) {
            if (zkClient == null || zkClient.getState() != CuratorFrameworkState.STARTED) {
                RetryPolicy retryPolicy = new ExponentialBackoffRetry(BASE_SLEEP_TIME_MS, MAX_RETRIES);
                zkClient = CuratorFrameworkFactory.builder()
                        .connectString(zookeeperAddress != null ? zookeeperAddress : DEFAULT_ZOOKEEPER_ADDRESS)
                        .retryPolicy(retryPolicy)
                        .sessionTimeoutMs(60 * 1000)
                        .connectionTimeoutMs(15 * 1000)
                        .build();
                zkClient.start();
                log.info("Curator client started successfully connecting to [{}]", zookeeperAddress);
            }
        }
        return zkClient;
    }

    /**
     * 测试 ZooKeeper 地址是否在线
     */
    private static boolean isZookeeperOnline(String address) {
        if (address == null) return false;
        try {
            String[] parts = address.split(":");
            String host = parts[0];
            int port = parts.length > 1 ? Integer.parseInt(parts[1]) : 2181;
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, port), 1000); // 1秒超时
                return true;
            }
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 创建持久节点
     */
    public static void createPersistentNode(CuratorFramework zkClient, String path) {
        if (zkClient == null) {
            log.debug("ZooKeeper client is offline, skipping persistent node creation for path: [{}]", path);
            return;
        }
        try {
            if (REGISTERED_PATH_SET.contains(path) || zkClient.checkExists().forPath(path) != null) {
                log.info("The persistent node already exists, path: [{}]", path);
            } else {
                zkClient.create().creatingParentsIfNeeded().withMode(CreateMode.PERSISTENT).forPath(path);
                log.info("Persistent node created successfully, path: [{}]", path);
            }
            REGISTERED_PATH_SET.add(path);
        } catch (Exception e) {
            log.error("Create persistent node for path [{}] failed", path, e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 创建临时节点
     */
    public static void createEphemeralNode(CuratorFramework zkClient, String path) {
        if (zkClient == null) {
            log.debug("ZooKeeper client is offline, skipping ephemeral node creation for path: [{}]", path);
            return;
        }
        try {
            if (REGISTERED_PATH_SET.contains(path) || zkClient.checkExists().forPath(path) != null) {
                log.info("The ephemeral node already exists, path: [{}]", path);
            } else {
                zkClient.create().creatingParentsIfNeeded().withMode(CreateMode.EPHEMERAL).forPath(path);
                log.info("Ephemeral node created successfully, path: [{}]", path);
            }
            REGISTERED_PATH_SET.add(path);
        } catch (Exception e) {
            log.error("Create ephemeral node for path [{}] failed", path, e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 获取指定服务下的所有子节点 (服务提供者地址)，并注册监听器
     */
    public static List<String> getChildrenNodes(CuratorFramework zkClient, String serviceName) {
        if (zkClient == null) {
            log.debug("ZooKeeper client is offline, returning empty providers for service: [{}]", serviceName);
            return Collections.emptyList();
        }
        if (SERVICE_ADDRESS_MAP.containsKey(serviceName)) {
            return SERVICE_ADDRESS_MAP.get(serviceName);
        }
        String servicePath = ZK_REGISTER_ROOT_PATH + "/" + serviceName;
        try {
            if (zkClient.checkExists().forPath(servicePath) == null) {
                return Collections.emptyList();
            }
            List<String> children = zkClient.getChildren().forPath(servicePath);
            SERVICE_ADDRESS_MAP.put(serviceName, children);
            registerWatcher(serviceName, zkClient);
            return children;
        } catch (Exception e) {
            log.error("Get children nodes for service [{}] failed", serviceName, e);
            return Collections.emptyList();
        }
    }

    /**
     * 注册对特定服务节点的子节点变更监听器
     */
    private static void registerWatcher(String serviceName, CuratorFramework zkClient) throws Exception {
        if (zkClient == null) return;
        String servicePath = ZK_REGISTER_ROOT_PATH + "/" + serviceName;
        zkClient.getChildren().usingWatcher((org.apache.curator.framework.api.CuratorWatcher) event -> {
            log.info("Children nodes changed for path [{}], event type: {}", event.getPath(), event.getType());
            try {
                if (zkClient.getState() == CuratorFrameworkState.STARTED && zkClient.checkExists().forPath(servicePath) != null) {
                    List<String> children = zkClient.getChildren().forPath(servicePath);
                    SERVICE_ADDRESS_MAP.put(serviceName, children);
                } else {
                    SERVICE_ADDRESS_MAP.remove(serviceName);
                }
            } catch (Exception e) {
                log.error("Watcher update for service [{}] failed", serviceName, e);
            }
            // 重新注册监听
            try {
                if (zkClient.getState() == CuratorFrameworkState.STARTED) {
                    registerWatcher(serviceName, zkClient);
                }
            } catch (Exception e) {
                log.error("Re-register watcher for service [{}] failed", serviceName, e);
            }
        }).forPath(servicePath);
    }

    /**
     * 清理某个服务端实例注册的所有临时节点
     */
    public static void clearRegistry(CuratorFramework zkClient, InetSocketAddress inetSocketAddress) {
        if (zkClient == null) return;
        String hostAndPort = inetSocketAddress.getHostString() + ":" + inetSocketAddress.getPort();
        REGISTERED_PATH_SET.stream().parallel().forEach(path -> {
            try {
                if (path.endsWith(hostAndPort)) {
                    if (zkClient.getState() == CuratorFrameworkState.STARTED && zkClient.checkExists().forPath(path) != null) {
                        zkClient.delete().forPath(path);
                        log.info("Successfully cleared registry path: [{}]", path);
                    }
                }
            } catch (Exception e) {
                log.error("Clear registry path [{}] failed", path, e);
            }
        });
    }
}
