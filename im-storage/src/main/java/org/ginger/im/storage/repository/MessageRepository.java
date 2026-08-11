package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.MessageEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;

@Repository
public interface MessageRepository extends JpaRepository<MessageEntity, Long>, JpaSpecificationExecutor<MessageEntity> {

    long countByChatType(Integer chatType);

    long countByCreatedTimeGreaterThanEqual(Date date);

    @Query("SELECT COUNT(DISTINCT m.senderId) FROM MessageEntity m WHERE m.createdTime >= :date")
    long countDistinctSenderIdByCreatedTimeGreaterThanEqual(@Param("date") Date date);

    Page<MessageEntity> findByChatType(Integer chatType, Pageable pageable);

    @Query("""
        SELECT m FROM MessageEntity m 
        WHERE m.chatType = 0 
          AND (:user1 IS NULL OR :user1 = '' OR m.senderId = :user1 OR m.receiverId = :user1)
          AND (:user2 IS NULL OR :user2 = '' OR m.senderId = :user2 OR m.receiverId = :user2)
          AND (:keyword IS NULL OR :keyword = '' OR m.content LIKE CONCAT('%', :keyword, '%'))
        ORDER BY m.id DESC
    """)
    Page<MessageEntity> searchPrivateMessages(
            @Param("user1") String user1,
            @Param("user2") String user2,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query("""
        SELECT m FROM MessageEntity m 
        WHERE m.chatType = 1 
          AND (:groupId IS NULL OR :groupId = '' OR m.receiverId = :groupId)
          AND (:senderId IS NULL OR :senderId = '' OR m.senderId = :senderId)
          AND (:keyword IS NULL OR :keyword = '' OR m.content LIKE CONCAT('%', :keyword, '%'))
        ORDER BY m.id DESC
    """)
    Page<MessageEntity> searchGroupMessages(
            @Param("groupId") String groupId,
            @Param("senderId") String senderId,
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
