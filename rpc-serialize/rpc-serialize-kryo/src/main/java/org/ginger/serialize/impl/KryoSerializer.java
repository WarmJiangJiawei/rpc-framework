package org.ginger.serialize.impl;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
import org.ginger.serialize.Serializer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * Kryo 序列化实现
 * Kryo 是线程不安全的，此处使用 ThreadLocal 保证线程安全
 *
 * @author ginger
 */
public class KryoSerializer implements Serializer {

    private final ThreadLocal<Kryo> kryoThreadLocal = ThreadLocal.withInitial(() -> {
        Kryo kryo = new Kryo();
        // 允许隐式注册（不强制提前 register 每个类，提高多模块下的开发灵活性与解耦度）
        kryo.setRegistrationRequired(false);
        // 使用 JavaSerializer 兜底 Throwable 及其子类，以解决 JDK 9+ 强封装下反射 Throwable.backtrace 字段的 Accessible 报错问题
        kryo.addDefaultSerializer(Throwable.class, new com.esotericsoftware.kryo.serializers.JavaSerializer());
        return kryo;
    });

    @Override
    public byte[] serialize(Object obj) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             Output output = new Output(baos)) {
            Kryo kryo = kryoThreadLocal.get();
            kryo.writeObject(output, obj);
            output.flush();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Kryo serialization failed", e);
        }
    }

    @Override
    public <T> T deserialize(byte[] bytes, Class<T> clazz) {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
             Input input = new Input(bais)) {
            Kryo kryo = kryoThreadLocal.get();
            return kryo.readObject(input, clazz);
        } catch (Exception e) {
            throw new RuntimeException("Kryo deserialization failed", e);
        }
    }

    @Override
    public byte getSerializerCode() {
        return (byte) 2; // Code 2 for Kryo
    }
}
