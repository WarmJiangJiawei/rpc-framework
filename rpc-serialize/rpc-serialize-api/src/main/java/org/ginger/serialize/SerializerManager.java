package org.ginger.serialize;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 序列化器管理器，负责注册与获取序列化器
 *
 * @author ginger
 */
public class SerializerManager {
    private static final Logger log = LoggerFactory.getLogger(SerializerManager.class);

    private static final Map<Byte, Serializer> SERIALIZER_MAP = new ConcurrentHashMap<>();

    static {
        // 通过 Java SPI 机制动态加载外部扩展的序列化器
        ServiceLoader<Serializer> serviceLoader = ServiceLoader.load(Serializer.class);
        for (Serializer serializer : serviceLoader) {
            register(serializer);
            log.info("Loaded serializer via SPI: {}, code: {}", 
                     serializer.getClass().getName(), serializer.getSerializerCode());
        }

        // 反射兜底机制，以防在单元测试或某些特殊 ClassLoader 下 SPI 无法加载
        tryLoadFallback("org.ginger.serialize.impl.JsonSerializer");
        tryLoadFallback("org.ginger.serialize.impl.KryoSerializer");
        tryLoadFallback("org.ginger.serialize.impl.ProtobufSerializer");
    }

    private static void tryLoadFallback(String className) {
        try {
            Class<?> clazz = Class.forName(className);
            Serializer serializer = (Serializer) clazz.getDeclaredConstructor().newInstance();
            register(serializer);
            log.info("Loaded serializer via reflection fallback: {}, code: {}", 
                     className, serializer.getSerializerCode());
        } catch (ClassNotFoundException e) {
            log.debug("Fallback serializer class {} not found, skipping.", className);
        } catch (Exception e) {
            log.warn("Failed to load fallback serializer: {}", className, e);
        }
    }

    /**
     * 手动注册序列化器
     *
     * @param serializer 序列化器实现
     */
    public static void register(Serializer serializer) {
        if (serializer == null) {
            return;
        }
        byte code = serializer.getSerializerCode();
        if (SERIALIZER_MAP.containsKey(code)) {
            log.warn("Serializer code {} is already registered by {}. Overwriting with {}",
                    code, SERIALIZER_MAP.get(code).getClass().getSimpleName(), serializer.getClass().getSimpleName());
        }
        SERIALIZER_MAP.put(code, serializer);
    }

    /**
     * 根据标识码获取序列化器
     *
     * @param code 序列化标识码
     * @return 序列化器
     */
    public static Serializer getSerializer(byte code) {
        Serializer serializer = SERIALIZER_MAP.get(code);
        if (serializer == null) {
            log.error("Serializer not found for code: {}", code);
            throw new IllegalArgumentException("Unknown serializer code: " + code);
        }
        return serializer;
    }
}
