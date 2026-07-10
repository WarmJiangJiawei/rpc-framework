package org.ginger.im.server.util;

import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

/**
 * Spring ApplicationContext 静态持有者
 * 允许在非 Spring 容器管理的对象（如 Netty 处理器、Disruptor 线程）中便捷获取 Spring Bean 实例
 *
 * @author ginger
 */
@Component
public class SpringContextHolder implements ApplicationContextAware {

    private static ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(ApplicationContext context) throws BeansException {
        SpringContextHolder.applicationContext = context;
    }

    /**
     * 获取 ApplicationContext
     */
    public static ApplicationContext getApplicationContext() {
        return applicationContext;
    }

    /**
     * 通过 Class 类型获取 Bean
     */
    public static <T> T getBean(Class<T> clazz) {
        if (applicationContext == null) {
            throw new IllegalStateException("ApplicationContext has not been initialized yet!");
        }
        return applicationContext.getBean(clazz);
    }

    /**
     * 通过 Bean 名称和 Class 类型获取 Bean
     */
    public static <T> T getBean(String name, Class<T> clazz) {
        if (applicationContext == null) {
            throw new IllegalStateException("ApplicationContext has not been initialized yet!");
        }
        return applicationContext.getBean(name, clazz);
    }
}
