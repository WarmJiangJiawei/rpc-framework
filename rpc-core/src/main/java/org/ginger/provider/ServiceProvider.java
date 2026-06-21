package org.ginger.provider;

/**
 * 保存和提供本地服务的接口
 *
 * @author ginger
 */
public interface ServiceProvider {
    /**
     * 发布本地服务实例到本地容器中
     *
     * @param service          具体服务的实例对象
     * @param serviceInterface 该服务实现的接口类 Class 对象
     */
    void publishService(Object service, Class<?> serviceInterface);

    /**
     * 根据服务全限定接口名查找并获取本地服务实例
     *
     * @param serviceName 服务名（接口全限定类名）
     * @return 服务实例对象
     */
    Object getService(String serviceName);
}
