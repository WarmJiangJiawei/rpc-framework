package org.ginger.registry;

import org.ginger.message.RpcRequest;

import java.net.InetSocketAddress;

/**
 * 服务发现接口
 *
 * @author ginger
 */
public interface ServiceDiscovery {
    /**
     * 根据 RPC 请求信息从注册中心查找服务地址
     *
     * @param rpcRequest RPC 请求信息对象
     * @return 提供服务的服务端地址
     */
    InetSocketAddress lookupService(RpcRequest rpcRequest);
}
