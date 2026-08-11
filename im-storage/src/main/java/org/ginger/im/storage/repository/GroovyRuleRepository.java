package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.GroovyRuleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface GroovyRuleRepository extends JpaRepository<GroovyRuleEntity, Long> {
    
    Optional<GroovyRuleEntity> findByRuleKey(String ruleKey);

    boolean existsByRuleKey(String ruleKey);
}
