package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.GroupMemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 群成员表 Spring Data JPA DAO/Repository
 *
 * @author ginger
 */
@Repository
public interface GroupMemberRepository extends JpaRepository<GroupMemberEntity, Long> {

    List<GroupMemberEntity> findByGroupId(String groupId);

    List<GroupMemberEntity> findByUserId(String userId);

    long countByGroupId(String groupId);

    Optional<GroupMemberEntity> findByGroupIdAndUserId(String groupId, String userId);

    boolean existsByGroupIdAndUserId(String groupId, String userId);

    @Transactional
    void deleteByGroupIdAndUserId(String groupId, String userId);

    @Transactional
    void deleteByGroupId(String groupId);
}
