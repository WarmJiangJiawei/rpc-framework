package org.ginger.im.business.service;

import io.minio.*;
import io.minio.http.Method;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.business.config.MinioProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.annotation.PostConstruct;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Base64;
import java.util.UUID;

/**
 * 商业级 MinIO 对象存储封装服务 (Encapsulated MinIO Storage Service)
 * 自动建立公开访问策略，生成可直接访问的 HTTPS/HTTP 图片直链 URL
 * 支持本地降级备份机制，保障高可用性
 *
 * @author ginger
 */
@Slf4j
@Service
public class MinioStorageService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MinioStorageService.class);

    @Autowired
    private MinioProperties minioProperties;

    @org.springframework.beans.factory.annotation.Value("${im.local-file-base-url:http://localhost:8081/uploads/}")
    private String localFileBaseUrl;

    private MinioClient minioClient;
    private boolean isMinioAvailable = false;

    private static final String LOCAL_UPLOAD_DIR = System.getProperty("user.dir") + "/uploads/";

    @PostConstruct
    public void init() {
        try {
            log.info("[MinioService] 初始化连接 MinIO 对象存储: {}", minioProperties.getEndpoint());
            minioClient = MinioClient.builder()
                    .endpoint(minioProperties.getEndpoint())
                    .credentials(minioProperties.getAccessKey(), minioProperties.getSecretKey())
                    .build();

            // 检查并创建默认存储桶，配置公开读取 Policy
            ensureBucketExists(minioProperties.getBucketName());
            isMinioAvailable = true;
            log.info("[MinioService] MinIO 存储桶 [{}] 连接就绪！直链 BaseURL: {}", 
                    minioProperties.getBucketName(), minioProperties.getPublicBaseUrl());
        } catch (Exception e) {
            log.warn("[MinioService] MinIO 连接暂未就绪，切换至本地磁盘存储降级模式。原因: {}", e.getMessage());
            isMinioAvailable = false;
        }
    }

    /**
     * 自动校验并创建存储桶，设置 Bucket Policy 为公开读取
     */
    private void ensureBucketExists(String bucketName) {
        try {
            boolean found = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build());
            if (!found) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
                log.info("[MinioService] 成功创建 MinIO 存储桶: {}", bucketName);
            }

            // 设置 Bucket 公开只读策略，确保生成的图片 URL 可以在浏览器/App 中直接免密访问
            String policy = """
                {
                  "Version": "2012-10-17",
                  "Statement": [
                    {
                      "Effect": "Allow",
                      "Principal": "*",
                      "Action": ["s3:GetObject"],
                      "Resource": ["arn:aws:s3:::%s/*"]
                    }
                  ]
                }
            """.formatted(bucketName);

            minioClient.setBucketPolicy(SetBucketPolicyArgs.builder()
                    .bucket(bucketName)
                    .config(policy)
                    .build());
        } catch (Exception e) {
            log.warn("[MinioService] 校验存储桶策略注意: {}", e.getMessage());
        }
    }

    /**
     * 1. 封装上传 MultipartFile 到 MinIO，返回可直接访问的公开 URL
     */
    public String uploadMultipartFile(MultipartFile file, String folder) {
        String extension = getFileExtension(file.getOriginalFilename());
        String objectName = buildObjectName(folder, extension);

        if (isMinioAvailable && minioClient != null) {
            try (InputStream is = file.getInputStream()) {
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(minioProperties.getBucketName())
                        .object(objectName)
                        .stream(is, file.getSize(), -1)
                        .contentType(file.getContentType() != null ? file.getContentType() : "application/octet-stream")
                        .build());

                String directUrl = buildDirectUrl(objectName);
                log.info("[MinioService] MultipartFile 直传 MinIO 成功: {}", directUrl);
                return directUrl;
            } catch (Exception e) {
                log.error("[MinioService] 写入 MinIO 异常，降级落盘: {}", e.getMessage());
            }
        }
        return uploadToLocalDisk(file);
    }

    /**
     * 2. 封装上传 Base64 格式图片到 MinIO，返回可直接访问的公开 URL
     */
    public String uploadBase64(String base64Data, String folder) {
        try {
            String pureBase64 = base64Data;
            String extension = ".jpg";
            if (base64Data.contains(",")) {
                String header = base64Data.split(",")[0];
                pureBase64 = base64Data.split(",")[1];
                if (header.contains("image/png")) extension = ".png";
                else if (header.contains("image/gif")) extension = ".gif";
                else if (header.contains("image/webp")) extension = ".webp";
            }

            byte[] bytes = Base64.getDecoder().decode(pureBase64);
            String objectName = buildObjectName(folder, extension);

            if (isMinioAvailable && minioClient != null) {
                try (InputStream is = new ByteArrayInputStream(bytes)) {
                    minioClient.putObject(PutObjectArgs.builder()
                            .bucket(minioProperties.getBucketName())
                            .object(objectName)
                            .stream(is, bytes.length, -1)
                            .contentType("image/" + extension.replace(".", ""))
                            .build());

                    String directUrl = buildDirectUrl(objectName);
                    log.info("[MinioService] Base64 图片直传 MinIO 成功: {}", directUrl);
                    return directUrl;
                } catch (Exception e) {
                    log.error("[MinioService] Base64 写入 MinIO 异常，降级落盘: {}", e.getMessage());
                }
            }
            return uploadBytesToLocalDisk(bytes, extension);
        } catch (Exception e) {
            log.error("[MinioService] 解析 Base64 图片失败", e);
            throw new RuntimeException("上传图片失败: " + e.getMessage());
        }
    }

    /**
     * 3. 拼接 MinIO 可直连访问的完整 HTTP/HTTPS 图片 URL
     */
    public String buildDirectUrl(String objectName) {
        String baseUrl = minioProperties.getPublicBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        if (!objectName.startsWith("/")) {
            objectName = "/" + objectName;
        }
        return baseUrl + objectName;
    }

    private String buildObjectName(String folder, String extension) {
        String datePrefix = new java.text.SimpleDateFormat("yyyy/MM/dd").format(new java.util.Date());
        String cleanFolder = (folder != null && !folder.trim().isEmpty()) ? folder.trim() : "images";
        return cleanFolder + "/" + datePrefix + "/" + UUID.randomUUID().toString().replace("-", "") + extension;
    }

    private String getFileExtension(String filename) {
        if (filename == null || !filename.contains(".")) return ".jpg";
        return filename.substring(filename.lastIndexOf("."));
    }

    private String uploadToLocalDisk(MultipartFile file) {
        try {
            File dir = new File(LOCAL_UPLOAD_DIR);
            if (!dir.exists()) dir.mkdirs();
            String fileName = UUID.randomUUID().toString() + getFileExtension(file.getOriginalFilename());
            File dest = new File(dir, fileName);
            file.transferTo(dest);
            String prefix = localFileBaseUrl.endsWith("/") ? localFileBaseUrl : localFileBaseUrl + "/";
            return prefix + fileName;
        } catch (Exception e) {
            throw new RuntimeException("本地降级落盘失败: " + e.getMessage());
        }
    }

    private String uploadBytesToLocalDisk(byte[] bytes, String extension) {
        try {
            File dir = new File(LOCAL_UPLOAD_DIR);
            if (!dir.exists()) dir.mkdirs();
            String fileName = UUID.randomUUID().toString() + extension;
            File dest = new File(dir, fileName);
            try (FileOutputStream fos = new FileOutputStream(dest)) {
                fos.write(bytes);
                fos.flush();
            }
            String prefix = localFileBaseUrl.endsWith("/") ? localFileBaseUrl : localFileBaseUrl + "/";
            return prefix + fileName;
        } catch (Exception e) {
            throw new RuntimeException("本地降级落盘失败: " + e.getMessage());
        }
    }
}
