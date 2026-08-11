package org.ginger.im.business;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * IM 业务微服务 Spring Boot 主启动类
 * 跨模块扫描 org.ginger.im 全包路径下的 JPA Entity 与 Repository 接口
 *
 * @author ginger
 */
@SpringBootApplication(scanBasePackages = {"org.ginger.im"})
@EntityScan(basePackages = {"org.ginger.im.storage.entity"})
@EnableJpaRepositories(basePackages = {"org.ginger.im.storage.repository"})
@org.springframework.cloud.client.discovery.EnableDiscoveryClient
public class ImBusinessApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImBusinessApplication.class, args);
    }
}
