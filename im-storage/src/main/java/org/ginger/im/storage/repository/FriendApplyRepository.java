package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FriendApplyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 好友申请 DAO Repository
 *
 * @author ginger
 */
@Repository
public interface FriendApplyRepository extends JpaRepository<FriendApplyEntity, Long> {

    List<FriendApplyEntity> findByTargetIdOrderByCreateTimeDesc(String targetId);

    boolean existsByApplicantIdAndTargetIdAndStatus(String applicantId, String targetId, Integer status);
}
