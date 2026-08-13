package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.ConversationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConversationRepository extends JpaRepository<ConversationEntity, Long> {
    
    Optional<ConversationEntity> findByUserIdAndPeerId(String userId, String peerId);

    List<ConversationEntity> findByUserIdOrderByIsTopDescLastMsgTimeDesc(String userId);
}
