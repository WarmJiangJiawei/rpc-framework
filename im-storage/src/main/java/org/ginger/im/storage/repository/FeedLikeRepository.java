package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FeedLikeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FeedLikeRepository extends JpaRepository<FeedLikeEntity, Long> {
    
    List<FeedLikeEntity> findByFeedId(String feedId);

    Optional<FeedLikeEntity> findByFeedIdAndUserId(String feedId, String userId);

    void deleteByFeedIdAndUserId(String feedId, String userId);

    void deleteByFeedId(String feedId);
}
