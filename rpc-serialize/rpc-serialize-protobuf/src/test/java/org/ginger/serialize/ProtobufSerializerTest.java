package org.ginger.serialize;

import com.google.protobuf.ByteString;
import org.ginger.serialize.impl.ProtobufSerializer;
import org.ginger.serialize.impl.proto.RpcRequestProto;
import org.junit.Assert;
import org.junit.Test;

/**
 * 原生 Protobuf 序列化器回归测试
 *
 * @author ginger
 */
public class ProtobufSerializerTest {

    @Test
    public void testProtobuf() {
        Serializer serializer = new ProtobufSerializer();

        // 构造自动编译生成的 Protobuf RpcRequestProto 实体对象
        RpcRequestProto requestProto = RpcRequestProto.newBuilder()
                .setRequestId("protobuf-req-111")
                .setInterfaceName("org.ginger.service.SomeService")
                .setMethodName("someMethod")
                .setParameters(ByteString.copyFrom(new byte[]{1, 2, 3}))
                .addParamTypes("java.lang.String")
                .build();

        // 1. 验证序列化
        byte[] bytes = serializer.serialize(requestProto);
        Assert.assertTrue(bytes.length > 0);

        // 2. 验证反射反序列化还原
        RpcRequestProto deserialized = serializer.deserialize(bytes, RpcRequestProto.class);
        Assert.assertEquals("protobuf-req-111", deserialized.getRequestId());
        Assert.assertEquals("org.ginger.service.SomeService", deserialized.getInterfaceName());
        Assert.assertEquals("someMethod", deserialized.getMethodName());
        Assert.assertEquals((byte) 1, deserialized.getParameters().byteAt(0));
        Assert.assertEquals("java.lang.String", deserialized.getParamTypes(0));
    }
}
