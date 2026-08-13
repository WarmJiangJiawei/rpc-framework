package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FeedCommentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FeedCommentRepository extends JpaRepository<FeedCommentEntity, Long> {
    
    List<FeedCommentEntity> findByFeedIdOrderByCreateTimeAsc(String feedId);

    void deleteByCommentId(String commentId);

    void deleteByFeedId(String feedId);
}
