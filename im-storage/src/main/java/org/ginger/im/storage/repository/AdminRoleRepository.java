package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.AdminRoleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AdminRoleRepository extends JpaRepository<AdminRoleEntity, Long> {
    Optional<AdminRoleEntity> findByRoleCode(String roleCode);
    boolean existsByRoleCode(String roleCode);
}
