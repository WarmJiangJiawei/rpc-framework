package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.GroupEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 群组主表 Spring Data JPA DAO/Repository
 *
 * @author ginger
 */
@Repository
public interface GroupRepository extends JpaRepository<GroupEntity, Long> {

    Optional<GroupEntity> findByGroupId(String groupId);

    boolean existsByGroupId(String groupId);
}
