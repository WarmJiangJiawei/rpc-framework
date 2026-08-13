package org.ginger.im.common.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * 高性能零第三方依赖 HMAC-SHA256 JWT Token 签发与快速解密工具类
 * 适用于 Netty 长连接握手鉴权与微服务 API Token 校验
 *
 * @author ginger
 */
public class JwtUtil {

    private static final String SECRET_KEY = "GingerIM_Enterprise_Super_Secret_Jwt_Signing_Key_2026";
    private static final long DEFAULT_EXPIRE_MS = 7 * 24 * 3600 * 1000L; // 默认 7 天有效
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 为指定用户签发 JWT Token
     */
    public static String generateToken(String userId) {
        return generateToken(userId, DEFAULT_EXPIRE_MS);
    }

    /**
     * 签发指定过期时间的 Token
     */
    public static String generateToken(String userId, long expireMs) {
        try {
            long now = System.currentTimeMillis();
            long exp = now + expireMs;

            // 1. Header
            ObjectNode header = MAPPER.createObjectNode();
            header.put("alg", "HS256");
            header.put("typ", "JWT");
            String encodedHeader = Base64.getUrlEncoder().withoutPadding().encodeToString(MAPPER.writeValueAsBytes(header));

            // 2. Payload
            ObjectNode payload = MAPPER.createObjectNode();
            payload.put("sub", userId);
            payload.put("iat", now / 1000);
            payload.put("exp", exp / 1000);
            String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(MAPPER.writeValueAsBytes(payload));

            // 3. Signature
            String unsignedToken = encodedHeader + "." + encodedPayload;
            String signature = hmacSha256(unsignedToken, SECRET_KEY);

            return unsignedToken + "." + signature;
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate JWT Token", e);
        }
    }

    /**
     * 校验 Token 合法性并解析出 userId。若无效或过期则返回 null
     */
    public static String validateAndGetUserId(String token) {
        if (token == null || token.trim().isEmpty()) return null;

        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) return null;

        try {
            String unsignedToken = parts[0] + "." + parts[1];
            String expectedSignature = hmacSha256(unsignedToken, SECRET_KEY);

            if (!expectedSignature.equals(parts[2])) {
                return null; // 签名不一致
            }

            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            com.fasterxml.jackson.databind.JsonNode payloadNode = MAPPER.readTree(payloadBytes);

            long exp = payloadNode.has("exp") ? payloadNode.get("exp").asLong() : 0;
            if (exp > 0 && (exp * 1000) < System.currentTimeMillis()) {
                return null; // Token 已过期
            }

            return payloadNode.has("sub") ? payloadNode.get("sub").asText() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String hmacSha256(String data, String secret) throws Exception {
        Mac sha256Hmac = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256Hmac.init(secretKey);
        byte[] hash = sha256Hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    }
}
