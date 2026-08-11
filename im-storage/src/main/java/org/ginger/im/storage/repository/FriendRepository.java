package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FriendEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Spring Data JPA 好友关系 DAO/Repository (100% 纯 JPA 查询)
 *
 * @author ginger
 */
@Repository
public interface FriendRepository extends JpaRepository<FriendEntity, Long> {

    List<FriendEntity> findByUserId(String userId);

    boolean existsByUserIdAndFriendId(String userId, String friendId);

    @Transactional
    void deleteByUserIdAndFriendId(String userId, String friendId);

    @Query("""
        SELECT f FROM FriendEntity f 
        WHERE (:userId IS NULL OR :userId = '' OR f.userId LIKE CONCAT('%', :userId, '%') OR f.friendId LIKE CONCAT('%', :userId, '%'))
        ORDER BY f.id DESC
    """)
    Page<FriendEntity> searchRelationships(@Param("userId") String userId, Pageable pageable);
}
