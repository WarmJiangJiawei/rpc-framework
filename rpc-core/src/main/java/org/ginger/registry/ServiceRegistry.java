package org.ginger.registry;

import java.net.InetSocketAddress;

/**
 * 服务注册接口
 *
 * @author ginger
 */
public interface ServiceRegistry {
    /**
     * 注册服务到注册中心
     *
     * @param serviceName 服务名称（通常是接口全类名）
     * @param inetSocketAddress 提供服务的服务端地址
     */
    void registerService(String serviceName, InetSocketAddress inetSocketAddress);
}
