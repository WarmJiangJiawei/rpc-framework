package org.ginger.im.business.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * MinIO 对象存储配置属性类
 * 支持自动配置 endpoint, accessKey, secretKey, bucketName 以及公网/内网直传访问 BaseURL
 *
 * @author ginger
 */
@Data
@Component
@ConfigurationProperties(prefix = "im.minio")
public class MinioProperties {

    // MinIO 服务 API 地址
    private String endpoint = "http://localhost:9000";

    // 访问密钥 Access Key
    private String accessKey = "minioadmin";

    // 密钥 Secret Key
    private String secretKey = "minioadmin";

    // 默认存储桶 Bucket
    private String bucketName = "ginger-im";

    // 图片与富媒体文件的对外 HTTP/HTTPS 直接访问 Base URL
    private String publicBaseUrl = "http://localhost:9000/ginger-im";

    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }

    public String getAccessKey() { return accessKey; }
    public void setAccessKey(String accessKey) { this.accessKey = accessKey; }

    public String getSecretKey() { return secretKey; }
    public void setSecretKey(String secretKey) { this.secretKey = secretKey; }

    public String getBucketName() { return bucketName; }
    public void setBucketName(String bucketName) { this.bucketName = bucketName; }

    public String getPublicBaseUrl() { return publicBaseUrl; }
    public void setPublicBaseUrl(String publicBaseUrl) { this.publicBaseUrl = publicBaseUrl; }
}
