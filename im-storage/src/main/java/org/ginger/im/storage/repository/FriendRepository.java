package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FriendEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Spring Data JPA 好友关系 DAO/Repository
 *
 * @author ginger
 */
@Repository
public interface FriendRepository extends JpaRepository<FriendEntity, Long> {

    List<FriendEntity> findByUserId(String userId);

    boolean existsByUserIdAndFriendId(String userId, String friendId);

    @Transactional
    void deleteByUserIdAndFriendId(String userId, String friendId);
}
