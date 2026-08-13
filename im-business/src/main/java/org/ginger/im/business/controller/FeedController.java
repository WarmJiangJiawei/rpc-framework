package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.*;
import org.ginger.im.storage.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 朋友圈 Feed 流与社交关系微服务 Controller
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business/feed")
public class FeedController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(FeedController.class);

    @Autowired(required = false)
    private FeedRepository feedRepository;

    @Autowired(required = false)
    private FeedMediaRepository feedMediaRepository;

    @Autowired(required = false)
    private FeedLikeRepository feedLikeRepository;

    @Autowired(required = false)
    private FeedCommentRepository feedCommentRepository;

    @Autowired(required = false)
    private FriendRepository friendRepository;

    /**
     * 1. 发布朋友圈动态 (支持图文/短视频)
     */
    @PostMapping("/publish")
    public Map<String, Object> publishFeed(@RequestBody Map<String, Object> payload) {
        Map<String, Object> response = new HashMap<>();
        String userId = (String) payload.get("userId");
        String content = (String) payload.get("content");
        String location = (String) payload.get("location");
        List<Map<String, Object>> mediaList = (List<Map<String, Object>>) payload.get("mediaList");

        if (userId == null || (content == null && (mediaList == null || mediaList.isEmpty()))) {
            response.put("success", false);
            response.put("message", "用户账号与内容/媒体文件不能同时为空");
            return response;
        }

        String feedId = "feed_" + UUID.randomUUID().toString().replace("-", "");

        if (feedRepository != null) {
            FeedEntity feedEntity = FeedEntity.builder()
                    .feedId(feedId)
                    .userId(userId)
                    .content(content)
                    .location(location)
                    .build();
            feedRepository.save(feedEntity);

            if (mediaList != null && feedMediaRepository != null) {
                int sortOrder = 0;
                for (Map<String, Object> media : mediaList) {
                    String url = (String) media.get("url");
                    Integer mediaType = media.containsKey("type") ? Integer.parseInt(media.get("type").toString()) : 0;
                    FeedMediaEntity mediaEntity = FeedMediaEntity.builder()
                            .feedId(feedId)
                            .mediaUrl(url)
                            .mediaType(mediaType)
                            .sortOrder(sortOrder++)
                            .build();
                    feedMediaRepository.save(mediaEntity);
                }
            }
        }

        log.info("用户 [{}] 成功发布朋友圈动态: feedId=[{}]", userId, feedId);
        response.put("success", true);
        response.put("feedId", feedId);
        response.put("message", "发布成功");
        return response;
    }

    /**
     * 2. 拉取好友朋友圈 Timeline (读扩散拉取好友及自己的动态)
     */
    @GetMapping("/timeline")
    public Map<String, Object> getTimeline(
            @RequestParam String userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Map<String, Object> response = new HashMap<>();
        List<Map<String, Object>> feedList = new ArrayList<>();

        if (feedRepository != null) {
            // 获取好友列表与自己
            List<String> targetUserIds = new ArrayList<>();
            targetUserIds.add(userId);

            if (friendRepository != null) {
                List<FriendEntity> friends = friendRepository.findByUserId(userId);
                for (FriendEntity f : friends) {
                    targetUserIds.add(f.getFriendId());
                }
            }

            List<FeedEntity> feeds = feedRepository.findByUserIdInOrderByCreateTimeDesc(
                    targetUserIds, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createTime")));

            for (FeedEntity f : feeds) {
                Map<String, Object> feedMap = new HashMap<>();
                feedMap.put("feedId", f.getFeedId());
                feedMap.put("userId", f.getUserId());
                feedMap.put("content", f.getContent());
                feedMap.put("location", f.getLocation());
                feedMap.put("createTime", f.getCreateTime());

                // 关联媒体附件
                if (feedMediaRepository != null) {
                    List<FeedMediaEntity> mediaEntities = feedMediaRepository.findByFeedIdOrderBySortOrderAsc(f.getFeedId());
                    feedMap.put("mediaList", mediaEntities);
                }

                // 关联点赞列表
                if (feedLikeRepository != null) {
                    List<FeedLikeEntity> likes = feedLikeRepository.findByFeedId(f.getFeedId());
                    feedMap.put("likes", likes);
                    feedMap.put("likedByMe", likes.stream().anyMatch(l -> l.getUserId().equals(userId)));
                }

                // 关联评论列表
                if (feedCommentRepository != null) {
                    List<FeedCommentEntity> comments = feedCommentRepository.findByFeedIdOrderByCreateTimeAsc(f.getFeedId());
                    feedMap.put("comments", comments);
                }

                feedList.add(feedMap);
            }
        }

        response.put("success", true);
        response.put("feeds", feedList);
        return response;
    }

    /**
     * 3. 点赞 / 取消点赞
     */
    @PostMapping("/like")
    public Map<String, Object> toggleLike(@RequestBody Map<String, String> payload) {
        Map<String, Object> response = new HashMap<>();
        String feedId = payload.get("feedId");
        String userId = payload.get("userId");

        if (feedId == null || userId == null) {
            response.put("success", false);
            response.put("message", "feedId与userId不能为空");
            return response;
        }

        if (feedLikeRepository != null) {
            Optional<FeedLikeEntity> existing = feedLikeRepository.findByFeedIdAndUserId(feedId, userId);
            if (existing.isPresent()) {
                feedLikeRepository.deleteByFeedIdAndUserId(feedId, userId);
                response.put("isLiked", false);
                response.put("message", "已取消点赞");
            } else {
                FeedLikeEntity likeEntity = FeedLikeEntity.builder()
                        .feedId(feedId)
                        .userId(userId)
                        .build();
                feedLikeRepository.save(likeEntity);
                response.put("isLiked", true);
                response.put("message", "点赞成功");
            }
        }

        response.put("success", true);
        return response;
    }

    /**
     * 4. 发表评论
     */
    @PostMapping("/comment")
    public Map<String, Object> addComment(@RequestBody Map<String, String> payload) {
        Map<String, Object> response = new HashMap<>();
        String feedId = payload.get("feedId");
        String userId = payload.get("userId");
        String replyUserId = payload.get("replyUserId");
        String content = payload.get("content");

        if (feedId == null || userId == null || content == null || content.trim().isEmpty()) {
            response.put("success", false);
            response.put("message", "参数不完整或评论内容为空");
            return response;
        }

        String commentId = "cmt_" + UUID.randomUUID().toString().replace("-", "");

        if (feedCommentRepository != null) {
            FeedCommentEntity commentEntity = FeedCommentEntity.builder()
                    .commentId(commentId)
                    .feedId(feedId)
                    .userId(userId)
                    .replyUserId(replyUserId)
                    .content(content.trim())
                    .build();
            feedCommentRepository.save(commentEntity);
        }

        response.put("success", true);
        response.put("commentId", commentId);
        response.put("message", "评论成功");
        return response;
    }

    /**
     * 5. 删除朋友圈动态
     */
    @PostMapping("/delete")
    public Map<String, Object> deleteFeed(@RequestBody Map<String, String> payload) {
        Map<String, Object> response = new HashMap<>();
        String feedId = payload.get("feedId");
        String userId = payload.get("userId");

        if (feedRepository != null) {
            Optional<FeedEntity> feed = feedRepository.findByFeedId(feedId);
            if (feed.isPresent() && feed.get().getUserId().equals(userId)) {
                feedRepository.deleteByFeedId(feedId);
                if (feedMediaRepository != null) feedMediaRepository.deleteByFeedId(feedId);
                if (feedLikeRepository != null) feedLikeRepository.deleteByFeedId(feedId);
                if (feedCommentRepository != null) feedCommentRepository.deleteByFeedId(feedId);

                response.put("success", true);
                response.put("message", "删除成功");
                return response;
            }
        }

        response.put("success", false);
        response.put("message", "删除失败，无权限或动态不存在");
        return response;
    }
}
