package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.StickerItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StickerItemRepository extends JpaRepository<StickerItemEntity, Long> {

    List<StickerItemEntity> findByPackIdOrderBySortOrderAsc(Long packId);

    void deleteByPackId(Long packId);
}
