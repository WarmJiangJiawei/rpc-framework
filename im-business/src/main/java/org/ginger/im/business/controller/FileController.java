package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.business.config.MinioProperties;
import org.ginger.im.business.service.MinioStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;

/**
 * 商业级文件与富媒体对象存储 REST Controller
 * 完美封装 MinIO 文件直传、Base64 图片直传及对外直接访问静态 URL 生成
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business/file")
@CrossOrigin(origins = "*")
public class FileController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(FileController.class);

    @Autowired
    private MinioStorageService minioStorageService;

    @Autowired
    private MinioProperties minioProperties;

    /**
     * 1. 标准 MultipartFile 文件/图片直传 MinIO
     */
    @PostMapping("/upload")
    public Map<String, Object> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "folder", defaultValue = "chat") String folder) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (file == null || file.isEmpty()) {
                response.put("success", false);
                response.put("message", "上传文件不能为空");
                return response;
            }

            String directUrl = minioStorageService.uploadMultipartFile(file, folder);

            response.put("success", true);
            response.put("url", directUrl);
            response.put("fileName", file.getOriginalFilename());
            response.put("size", file.getSize());
            return response;

        } catch (Exception e) {
            log.error("文件上传 MinIO 失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "文件上传失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. Base64 格式图片直传 MinIO
     */
    @PostMapping("/upload-base64")
    public Map<String, Object> uploadBase64(
            @RequestParam("base64Data") String base64Data,
            @RequestParam(value = "folder", defaultValue = "avatars") String folder) {
        Map<String, Object> response = new HashMap<>();
        try {
            if (base64Data == null || base64Data.trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "Base64 数据不能为空");
                return response;
            }

            String directUrl = minioStorageService.uploadBase64(base64Data, folder);

            response.put("success", true);
            response.put("url", directUrl);
            return response;

        } catch (Exception e) {
            log.error("Base64 图片上传失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "图片上传失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 3. 查询当前 MinIO 存储服务配置与健康状态
     */
    @GetMapping("/config")
    public Map<String, Object> getMinioConfig() {
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("endpoint", minioProperties.getEndpoint());
        response.put("bucketName", minioProperties.getBucketName());
        response.put("publicBaseUrl", minioProperties.getPublicBaseUrl());
        return response;
    }
}
