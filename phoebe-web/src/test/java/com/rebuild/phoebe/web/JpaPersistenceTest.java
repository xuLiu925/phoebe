package com.rebuild.phoebe.web;

import com.rebuild.phoebe.domain.entity.EnterpriseKnowledge;
import com.rebuild.phoebe.domain.repository.EnterpriseKnowledgeRepository;
import com.rebuild.phoebe.domain.service.AssetService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JPA 持久层：审计字段、乐观锁、逻辑删除。 */
@SpringBootTest
@Transactional
class JpaPersistenceTest extends TestSupport {
    @Autowired AssetService assetService;
    @Autowired EnterpriseKnowledgeRepository knowledgeRepository;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbc;

    @Test
    void auditFieldsAndVersionAreMaintained() {
        asAdvertiser(1);
        EnterpriseKnowledge k = assetService.saveKnowledge(null, "新知识", "内容");
        assertThat(k.getId()).isNotNull();
        assertThat(k.getCreatedAt()).isNotNull();
        assertThat(k.getUpdatedAt()).isNotNull();
        assertThat(k.getCreator()).isEqualTo("test1");
        assertThat(k.getVersion()).isZero();

        asAdvertiser(1);
        assetService.saveKnowledge(k.getId(), "改过的知识", "内容");
        entityManager.flush();
        entityManager.clear();
        EnterpriseKnowledge reloaded = knowledgeRepository.findById(k.getId()).orElseThrow();
        assertThat(reloaded.getTitle()).isEqualTo("改过的知识");
        assertThat(reloaded.getVersion()).isEqualTo(1);
        assertThat(reloaded.getCreator()).isEqualTo("test1");
        assertThat(reloaded.getUpdater()).isEqualTo("test1");
    }

    @Test
    void staleVersionIsRejected() {
        EnterpriseKnowledge stale = knowledgeRepository.findById(2L).orElseThrow();
        entityManager.detach(stale);
        jdbc.update("UPDATE pb_enterprise_knowledge SET version = version + 1 WHERE id = 2");
        stale.setTitle("并发修改");
        assertThatThrownBy(() -> knowledgeRepository.saveAndFlush(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void softDeletedRowsAreHiddenButKept() {
        asAdvertiser(1);
        assetService.deleteKnowledge(1L);
        entityManager.flush();
        entityManager.clear();
        assertThat(knowledgeRepository.findById(1L)).isEmpty();
        assertThat(assetService.knowledge()).extracting(EnterpriseKnowledge::getId).doesNotContain(1L);
        assertThat(jdbc.queryForObject("SELECT deleted FROM pb_enterprise_knowledge WHERE id = 1", Integer.class)).isEqualTo(1);
    }
}
