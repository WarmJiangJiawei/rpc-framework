package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.AdminRoleMenuEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AdminRoleMenuRepository extends JpaRepository<AdminRoleMenuEntity, Long> {
    List<AdminRoleMenuEntity> findByRoleId(Long roleId);
    void deleteByRoleId(Long roleId);
    void deleteByMenuId(Long menuId);
}
