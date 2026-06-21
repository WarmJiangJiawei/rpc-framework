package org.ginger.serialize.impl;

import com.google.protobuf.MessageLite;
import org.ginger.serialize.Serializer;

/**
 * 原生 Protobuf 序列化实现
 * 使用反射机制动态调用生成的 Message 类的静态 parseFrom 方法
 *
 * @author ginger
 */
public class ProtobufSerializer implements Serializer {

    @Override
    public byte[] serialize(Object obj) {
        if (obj instanceof MessageLite) {
            return ((MessageLite) obj).toByteArray();
        }
        throw new IllegalArgumentException("ProtobufSerializer only supports serializing com.google.protobuf.MessageLite objects");
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T deserialize(byte[] bytes, Class<T> clazz) {
        try {
            // 通过反射调用 Protobuf 生成的 Java 类的静态解析方法
            java.lang.reflect.Method method = clazz.getDeclaredMethod("parseFrom", byte[].class);
            return (T) method.invoke(null, (Object) bytes);
        } catch (Exception e) {
            throw new RuntimeException("Protobuf deserialization failed for class: " + clazz.getName(), e);
        }
    }

    @Override
    public byte getSerializerCode() {
        return (byte) 3; // Code 3 for Protobuf
    }
}
