package org.ginger.loadbalance;

import org.ginger.message.RpcRequest;

import java.util.List;

/**
 * 负载均衡接口
 *
 * @author ginger
 */
public interface LoadBalance {
    /**
     * 在备选的多个服务地址中，选择一个合适的目标地址
     *
     * @param serviceAddresses 候选服务地址列表
     * @param rpcRequest       RPC 请求信息（可用于一致性哈希等策略）
     * @return 选中的地址（格式如 127.0.0.1:9999）
     */
    String selectServiceAddress(List<String> serviceAddresses, RpcRequest rpcRequest);
}
