package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA IM 用户核心 DAO/Repository
 * 彻底消除硬编码 SQL 字符串
 *
 * @author ginger
 */
@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    /**
     * 校验 User ID 是否存在
     */
    boolean existsByUserId(String userId);

    /**
     * 根据 User ID 检索用户对象
     */
    Optional<UserEntity> findByUserId(String userId);
}
