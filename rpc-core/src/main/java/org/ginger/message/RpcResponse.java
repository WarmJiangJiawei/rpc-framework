package org.ginger.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * RPC 响应消息体
 *
 * @author ginger
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RpcResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    /**
     * 请求唯一 ID，用于与请求匹配
     */
    private String requestId;

    /**
     * 响应状态码 (例如: 200 成功，500 失败)
     */
    private Integer statusCode;

    /**
     * 响应状态的补充信息
     */
    private String message;

    /**
     * 方法调用返回的结果数据
     */
    private Object data;
}
