package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.GroupEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 群组主表 Spring Data JPA DAO/Repository (100% 纯 JPA 查询)
 *
 * @author ginger
 */
@Repository
public interface GroupRepository extends JpaRepository<GroupEntity, Long> {

    Optional<GroupEntity> findByGroupId(String groupId);

    List<GroupEntity> findByGroupIdIn(List<String> groupIds);

    boolean existsByGroupId(String groupId);

    @Query("""
        SELECT g FROM GroupEntity g 
        WHERE (:query IS NULL OR :query = '' OR g.groupId LIKE CONCAT('%', :query, '%') OR g.groupName LIKE CONCAT('%', :query, '%'))
        ORDER BY g.id DESC
    """)
    Page<GroupEntity> searchGroups(@Param("query") String query, Pageable pageable);
}
