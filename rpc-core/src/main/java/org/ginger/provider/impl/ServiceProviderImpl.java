package org.ginger.provider.impl;

import org.ginger.provider.ServiceProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ServiceProvider 默认实现类
 *
 * @author ginger
 */
public class ServiceProviderImpl implements ServiceProvider {
    private static final Logger log = LoggerFactory.getLogger(ServiceProviderImpl.class);

    /**
     * 保存本地服务实例的 Map。Key 是服务名（接口全类名），Value 是服务实例对象
     */
    private final Map<String, Object> serviceMap = new ConcurrentHashMap<>();
    
    /**
     * 保存已注册服务名的 Set，防止重复注册
     */
    private final Set<String> registeredService = ConcurrentHashMap.newKeySet();

    @Override
    public void publishService(Object service, Class<?> serviceInterface) {
        String serviceName = serviceInterface.getName();
        if (registeredService.contains(serviceName)) {
            return;
        }
        registeredService.add(serviceName);
        serviceMap.put(serviceName, service);
        log.info("Publish service: {} to local provider registry", serviceName);
    }

    @Override
    public Object getService(String serviceName) {
        Object service = serviceMap.get(serviceName);
        if (null == service) {
            log.error("Service {} not found in local provider registry", serviceName);
            throw new IllegalArgumentException("Service not found: " + serviceName);
        }
        return service;
    }
}
