package org.ginger.im.storage.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "im_feed_comment")
public class FeedCommentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "comment_id", nullable = false, unique = true, length = 64)
    private String commentId;

    @Column(name = "feed_id", nullable = false, length = 64)
    private String feedId;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "reply_user_id", length = 64)
    private String replyUserId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "create_time", insertable = false, updatable = false)
    private Date createTime;
}
