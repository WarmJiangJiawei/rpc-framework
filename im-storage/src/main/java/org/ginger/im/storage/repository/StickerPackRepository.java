package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.StickerPackEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StickerPackRepository extends JpaRepository<StickerPackEntity, Long> {

    Optional<StickerPackEntity> findByPackKey(String packKey);

    List<StickerPackEntity> findByStatusOrderBySortOrderAsc(Integer status);

    List<StickerPackEntity> findByPackTypeAndStatusOrderBySortOrderAsc(Integer packType, Integer status);
}
