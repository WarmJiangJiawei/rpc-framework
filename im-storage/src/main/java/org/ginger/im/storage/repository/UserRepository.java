package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA IM 用户核心 DAO/Repository
 * 100% 纯 JPA 查询
 *
 * @author ginger
 */
@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    boolean existsByUserId(String userId);

    Optional<UserEntity> findByUserId(String userId);

    @Query("""
        SELECT u FROM UserEntity u 
        WHERE (:query IS NULL OR :query = '' OR u.userId LIKE CONCAT('%', :query, '%') OR u.nickname LIKE CONCAT('%', :query, '%'))
        ORDER BY u.id DESC
    """)
    Page<UserEntity> searchUsers(@Param("query") String query, Pageable pageable);
}
