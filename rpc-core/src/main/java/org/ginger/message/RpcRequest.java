package org.ginger.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * RPC 请求消息体
 *
 * @author ginger
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RpcRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    /**
     * 请求唯一 ID
     */
    private String requestId;

    /**
     * 调用的接口名称
     */
    private String interfaceName;

    /**
     * 调用的方法名称
     */
    private String methodName;

    /**
     * 方法调用参数
     */
    private Object[] parameters;

    /**
     * 方法参数类型
     */
    private Class<?>[] paramTypes;
}
