package org.ginger.im.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot 应用程序引导类
 * 同时承载 Spring Boot Web (Tomcat) 和后台挂载的 Netty IM 节点进程
 *
 * @author ginger
 */
@SpringBootApplication
@MapperScan("org.ginger.im.db.mapper")
public class IMServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(IMServerApplication.class, args);
    }
}
