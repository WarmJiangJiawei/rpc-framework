package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.UserStickerPackEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserStickerPackRepository extends JpaRepository<UserStickerPackEntity, Long> {

    List<UserStickerPackEntity> findByUserId(String userId);

    List<UserStickerPackEntity> findByPackId(Long packId);

    void deleteByPackId(Long packId);

    void deleteByUserIdAndPackId(String userId, Long packId);
}
