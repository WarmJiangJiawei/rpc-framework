package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.StickerItemEntity;
import org.ginger.im.storage.entity.StickerPackEntity;
import org.ginger.im.storage.entity.UserStickerPackEntity;
import org.ginger.im.storage.repository.StickerItemRepository;
import org.ginger.im.storage.repository.StickerPackRepository;
import org.ginger.im.storage.repository.UserStickerPackRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 客户端表情包数据拉取 REST Controller
 * 支持根据 userId 区分并返回全员通用表情包与当前用户有权限的专属表情包
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business/sticker")
@CrossOrigin(origins = "*")
public class StickerController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(StickerController.class);

    @Autowired
    private StickerPackRepository stickerPackRepository;

    @Autowired
    private StickerItemRepository stickerItemRepository;

    @Autowired
    private UserStickerPackRepository userStickerPackRepository;

    /**
     * 拉取特定用户可用的所有表情包列表 (全局通用 + 专属授权)
     */
    @GetMapping("/my-packs")
    public Map<String, Object> getMyStickerPacks(@RequestParam("userId") String userId) {
        Map<String, Object> response = new HashMap<>();
        try {
            String cleanUserId = userId != null ? userId.trim() : "anonymous";

            // 1. 查询所有全局通用包 (packType == 0 && status == 1)
            List<StickerPackEntity> globalPacks = stickerPackRepository.findByPackTypeAndStatusOrderBySortOrderAsc(0, 1);

            // 2. 查询当前用户被授权的专属包 IDs (packType == 1)
            List<UserStickerPackEntity> userLinks = userStickerPackRepository.findByUserId(cleanUserId);
            Set<Long> customPackIds = userLinks.stream().map(UserStickerPackEntity::getPackId).collect(Collectors.toSet());

            List<StickerPackEntity> authorizedCustomPacks = new ArrayList<>();
            if (!customPackIds.isEmpty()) {
                for (Long pid : customPackIds) {
                    Optional<StickerPackEntity> pOpt = stickerPackRepository.findById(pid);
                    if (pOpt.isPresent() && pOpt.get().getStatus() == 1) {
                        authorizedCustomPacks.add(pOpt.get());
                    }
                }
            }

            // 合并专辑
            List<StickerPackEntity> finalPacks = new ArrayList<>();
            finalPacks.addAll(globalPacks);
            finalPacks.addAll(authorizedCustomPacks);
            finalPacks.sort(Comparator.comparingInt(StickerPackEntity::getSortOrder));

            // 构建带有子项图解的树结构
            List<Map<String, Object>> packListWithItems = new ArrayList<>();
            for (StickerPackEntity pack : finalPacks) {
                Map<String, Object> map = new HashMap<>();
                map.put("id", pack.getId());
                map.put("packKey", pack.getPackKey());
                map.put("packName", pack.getPackName());
                map.put("coverUrl", pack.getCoverUrl());
                map.put("packType", pack.getPackType()); // 0-通用, 1-专属
                
                List<StickerItemEntity> items = stickerItemRepository.findByPackIdOrderBySortOrderAsc(pack.getId());
                map.put("items", items);
                packListWithItems.add(map);
            }

            response.put("success", true);
            response.put("userId", cleanUserId);
            response.put("packs", packListWithItems);
            return response;

        } catch (Exception e) {
            log.error("拉取用户可用表情包失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "拉取失败: " + e.getMessage());
            return response;
        }
    }
}
