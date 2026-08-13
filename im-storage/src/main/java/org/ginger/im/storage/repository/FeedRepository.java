package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FeedEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FeedRepository extends JpaRepository<FeedEntity, Long> {
    
    Optional<FeedEntity> findByFeedId(String feedId);

    List<FeedEntity> findByUserIdInOrderByCreateTimeDesc(List<String> userIds, Pageable pageable);

    void deleteByFeedId(String feedId);
}
