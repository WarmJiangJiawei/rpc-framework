package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.SystemNoticeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 系统公告与安全风控广播通知 Repository
 *
 * @author ginger
 */
@Repository
public interface SystemNoticeRepository extends JpaRepository<SystemNoticeEntity, Long> {
    List<SystemNoticeEntity> findByUserIdOrUserIdIsNullOrderByCreateTimeDesc(String userId);
}
