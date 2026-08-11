package org.ginger.im.storage.repository;

import org.ginger.im.storage.entity.GroovyRuleVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GroovyRuleVersionRepository extends JpaRepository<GroovyRuleVersionEntity, Long> {

    List<GroovyRuleVersionEntity> findByRuleKeyOrderByCreatedTimeDesc(String ruleKey);

    List<GroovyRuleVersionEntity> findByRuleKeyOrderByIdDesc(String ruleKey);
}
