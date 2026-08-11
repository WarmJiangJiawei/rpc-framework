package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.AdminMenuEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AdminMenuRepository extends JpaRepository<AdminMenuEntity, Long> {
    List<AdminMenuEntity> findByParentIdOrderBySortOrderAsc(Long parentId);
    List<AdminMenuEntity> findAllByOrderBySortOrderAsc();
    void deleteByParentId(Long parentId);
    boolean existsByPermCode(String permCode);
}
