package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 商业级富媒体文件与图片资源服务 REST Controller
 * 支持二进制/Base64 图片落盘，生成静态静态访问资源 URL
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business/file")
public class FileController {

    private static final String UPLOAD_DIR = System.getProperty("user.dir") + "/uploads/";

    /**
     * 1. Base64 格式图片快捷上传
     */
    @PostMapping("/upload-base64")
    public Map<String, Object> uploadBase64(@RequestParam("base64Data") String base64Data) {
        Map<String, Object> response = new HashMap<>();
        try {
            File dir = new File(UPLOAD_DIR);
            if (!dir.exists()) {
                dir.mkdirs();
            }

            String pureBase64 = base64Data;
            if (base64Data.contains(",")) {
                pureBase64 = base64Data.split(",")[1];
            }

            byte[] bytes = Base64.getDecoder().decode(pureBase64);
            String fileName = UUID.randomUUID().toString() + ".jpg";
            File targetFile = new File(dir, fileName);

            try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                fos.write(bytes);
                fos.flush();
            }

            String fileUrl = "http://10.0.2.2:8081/uploads/" + fileName;
            log.info("Base64 图片上传成功：{}", fileUrl);

            response.put("success", true);
            response.put("url", fileUrl);
            response.put("fileName", fileName);
            return response;

        } catch (Exception e) {
            log.error("图片上传失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "上传失败: " + e.getMessage());
            return response;
        }
    }
}
