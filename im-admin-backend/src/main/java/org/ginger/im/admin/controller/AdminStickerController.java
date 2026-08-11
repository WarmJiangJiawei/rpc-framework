package org.ginger.im.admin.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.StickerItemEntity;
import org.ginger.im.storage.entity.StickerPackEntity;
import org.ginger.im.storage.entity.UserStickerPackEntity;
import org.ginger.im.storage.repository.StickerItemRepository;
import org.ginger.im.storage.repository.StickerPackRepository;
import org.ginger.im.storage.repository.UserStickerPackRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 表情包与图片资产中台 REST Controller
 * 支持新建表情包专辑 (全局通用 vs 特定用户专属)、MinIO 上传关联及用户授权
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/sticker")
@CrossOrigin(origins = "*")
public class AdminStickerController {

    @Autowired
    private StickerPackRepository stickerPackRepository;

    @Autowired
    private StickerItemRepository stickerItemRepository;

    @Autowired
    private UserStickerPackRepository userStickerPackRepository;

    /**
     * 1. 查询所有表情包专辑及所属贴纸图、已授权用户列表
     */
    @GetMapping("/pack/list")
    public Map<String, Object> getStickerPackList() {
        Map<String, Object> response = new HashMap<>();
        try {
            List<StickerPackEntity> packs = stickerPackRepository.findAll();
            List<Map<String, Object>> resultList = new ArrayList<>();

            for (StickerPackEntity pack : packs) {
                Map<String, Object> map = new HashMap<>();
                map.put("id", pack.getId());
                map.put("packKey", pack.getPackKey());
                map.put("packName", pack.getPackName());
                map.put("coverUrl", pack.getCoverUrl());
                map.put("packType", pack.getPackType()); // 0-通用, 1-专属
                map.put("status", pack.getStatus());
                map.put("sortOrder", pack.getSortOrder());
                map.put("createTime", pack.getCreateTime());

                // 查询包含的表情图片项
                List<StickerItemEntity> items = stickerItemRepository.findByPackIdOrderBySortOrderAsc(pack.getId());
                map.put("items", items);

                // 若为特定用户专属 (packType == 1)，查询已授权的 IM 用户 ID 列表
                if (pack.getPackType() != null && pack.getPackType() == 1) {
                    List<UserStickerPackEntity> userLinks = userStickerPackRepository.findByPackId(pack.getId());
                    List<String> assignedUserIds = userLinks.stream().map(UserStickerPackEntity::getUserId).collect(Collectors.toList());
                    map.put("assignedUserIds", assignedUserIds);
                } else {
                    map.put("assignedUserIds", Collections.emptyList());
                }

                resultList.add(map);
            }

            response.put("success", true);
            response.put("packs", resultList);
            return response;
        } catch (Exception e) {
            log.error("获取表情包列表失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "获取失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 创建表情包专辑
     */
    @PostMapping("/pack/create")
    public Map<String, Object> createStickerPack(@RequestBody Map<String, Object> payload) {
        Map<String, Object> response = new HashMap<>();
        try {
            String packKey = (String) payload.get("packKey");
            String packName = (String) payload.get("packName");
            String coverUrl = (String) payload.get("coverUrl");
            Integer packType = payload.containsKey("packType") ? Integer.parseInt(payload.get("packType").toString()) : 0;

            if (packKey == null || packKey.trim().isEmpty() || packName == null || packName.trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "专辑 Key 与专辑名称不能为空");
                return response;
            }

            String cleanKey = packKey.trim();
            if (stickerPackRepository.findByPackKey(cleanKey).isPresent()) {
                response.put("success", false);
                response.put("message", "表情包 Key [" + cleanKey + "] 已存在");
                return response;
            }

            StickerPackEntity pack = StickerPackEntity.builder()
                    .packKey(cleanKey)
                    .packName(packName.trim())
                    .coverUrl(coverUrl)
                    .packType(packType)
                    .status(1)
                    .sortOrder(0)
                    .build();

            stickerPackRepository.save(pack);
            log.info("管理员新建表情包专辑 [{}] - 类型: {}", packName, packType == 0 ? "全员通用" : "特定用户专属");

            response.put("success", true);
            response.put("message", "表情包专辑 [" + packName + "] 创建成功！");
            return response;
        } catch (Exception e) {
            log.error("创建表情包专辑失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "创建失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 3. 向指定表情包中添加表情图片
     */
    @PostMapping("/item/add")
    public Map<String, Object> addStickerItem(@RequestBody Map<String, Object> payload) {
        Map<String, Object> response = new HashMap<>();
        try {
            Long packId = Long.parseLong(payload.get("packId").toString());
            String title = (String) payload.get("title");
            String imgUrl = (String) payload.get("imgUrl");

            if (imgUrl == null || imgUrl.trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "表情图片地址不能为空");
                return response;
            }

            StickerItemEntity item = StickerItemEntity.builder()
                    .packId(packId)
                    .title(title != null ? title : "表情图片")
                    .imgUrl(imgUrl.trim())
                    .sortOrder(0)
                    .build();

            stickerItemRepository.save(item);
            log.info("向表情包专辑 [ID={}] 添加新表情图片: {}", packId, imgUrl);

            response.put("success", true);
            response.put("item", item);
            response.put("message", "表情图片添加成功！");
            return response;
        } catch (Exception e) {
            log.error("添加表情图片失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "添加失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 4. 为特定专属表情包授权 IM 用户 ID 列表
     */
    @PostMapping("/pack/assign-users")
    @Transactional
    public Map<String, Object> assignUsersToPack(@RequestBody Map<String, Object> payload) {
        Map<String, Object> response = new HashMap<>();
        try {
            Long packId = Long.parseLong(payload.get("packId").toString());
            @SuppressWarnings("unchecked")
            List<String> userIds = (List<String>) payload.get("userIds");

            // 先清除旧授权
            userStickerPackRepository.deleteByPackId(packId);

            if (userIds != null && !userIds.isEmpty()) {
                for (String uid : userIds) {
                    if (uid != null && !uid.trim().isEmpty()) {
                        userStickerPackRepository.save(UserStickerPackEntity.builder()
                                .packId(packId)
                                .userId(uid.trim())
                                .build());
                    }
                }
            }

            log.info("管理员成功为专属表情包 [ID={}] 重新授权用户列表: {}", packId, userIds);

            response.put("success", true);
            response.put("message", "专属表情包授权绑定更新成功！已为指定用户开启全功能访问。");
            return response;
        } catch (Exception e) {
            log.error("授权表情包给用户失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "授权失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 5. 删除表情图片节点
     */
    @PostMapping("/item/delete")
    public Map<String, Object> deleteStickerItem(@RequestParam("itemId") Long itemId) {
        Map<String, Object> response = new HashMap<>();
        try {
            stickerItemRepository.deleteById(itemId);
            response.put("success", true);
            response.put("message", "表情图片已从专辑中删除");
            return response;
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "删除失败: " + e.getMessage());
            return response;
        }
    }
}
