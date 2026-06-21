package org.ginger.serialize;

/**
 * 序列化接口，所有序列化算法都必须实现该接口
 *
 * @author ginger
 */
public interface Serializer {
    /**
     * 序列化：将对象转换为字节数组
     *
     * @param obj 要序列化的对象
     * @return 字节数组
     */
    byte[] serialize(Object obj);

    /**
     * 反序列化：将字节数组转换为指定类对象
     *
     * @param bytes 字节数组
     * @param clazz 目标类的 Class 对象
     * @param <T>   目标类型
     * @return 反序列化后的对象
     */
    <T> T deserialize(byte[] bytes, Class<T> clazz);

    /**
     * 获取序列化算法标识码 (对应头信息中的序列化参数)
     *
     * @return 算法标识码
     */
    byte getSerializerCode();
}
