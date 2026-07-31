package org.ginger.im.client.config

/**
 * 全局应用统一配置文件
 *
 * 【关于后端 IP 说明】：
 * 1. 如果在 Android 官方模拟器（Emulator）中运行，模拟器访问宿主电脑本机的标准 IP 是 10.0.2.2
 * 2. 如果连接真实手机，请将 businessHost 改为您电脑在局域网的 IP (例如 192.168.1.100)
 * 3. 如果在同机单元测试/桌面环境下运行，可以设为 127.0.0.1
 *
 * @author ginger
 */
object AppConfig {
    // 默认后端微服务 IP (模拟器默认使用 10.0.2.2 访问本机 8081 端口)
    var businessHost: String = "10.0.2.2"

    // 默认业务微服务端口
    var businessPort: Int = 8081

    // 拼接 REST API 根地址
    val baseUrl: String
        get() = "http://$businessHost:$businessPort"
}
