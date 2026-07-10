package org.ginger.im.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Spring Boot 命令行运行器
 * 在 Spring 容器成功启动后，在独立后台线程中挂载并启动 Netty 服务，以防阻塞 Spring 主线程
 *
 * @author ginger
 */
@Component
public class NettyBootRunner implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(NettyBootRunner.class);

    @Override
    public void run(String... args) throws Exception {
        String host = "127.0.0.1";
        int imPort = 9001;
        int rpcPort = 8001;
        int wsPort = imPort + 2; // 9003

        log.info("Bootstrapping Netty IM Node in background thread...");
        IMServerApp app = new IMServerApp(host, imPort, rpcPort, wsPort);

        // 启动后台线程运行 Netty 通信网关 (TCP 9001 & WebSocket 9003)
        Thread nettyThread = new Thread(() -> {
            try {
                // Redis 默认使用 127.0.0.1:6379 缓存活跃会话及路由
                app.start("127.0.0.1", 6379);
            } catch (Exception e) {
                log.error("Netty IM Server start crashed!", e);
            }
        }, "netty-launcher-thread");

        nettyThread.start();

        // 注册 JVM 优雅关闭钩子以便优雅清理 Zookeeper 与 Redis 会话
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("JVM shutdown detected, stopping Netty node...");
            app.stop();
        }));
    }
}
