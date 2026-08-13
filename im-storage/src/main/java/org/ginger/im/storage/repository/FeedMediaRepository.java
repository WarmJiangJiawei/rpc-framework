package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FeedMediaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FeedMediaRepository extends JpaRepository<FeedMediaEntity, Long> {
    
    List<FeedMediaEntity> findByFeedIdOrderBySortOrderAsc(String feedId);

    void deleteByFeedId(String feedId);
}
