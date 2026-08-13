package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.FileIndexEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 聊天文件与媒体索引中心 Repository
 *
 * @author ginger
 */
@Repository
public interface FileIndexRepository extends JpaRepository<FileIndexEntity, Long> {
    List<FileIndexEntity> findByUploaderIdAndFileTypeOrderByCreateTimeDesc(String uploaderId, Integer fileType);
    List<FileIndexEntity> findByPeerIdOrderByCreateTimeDesc(String peerId);
}
