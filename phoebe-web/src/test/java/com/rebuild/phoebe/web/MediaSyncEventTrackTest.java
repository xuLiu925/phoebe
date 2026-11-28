package com.rebuild.phoebe.web;

import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoFacade;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoRequest;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoZhidaoException;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.entity.EventTrack;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import com.rebuild.phoebe.domain.repository.AuditTaskRepository;
import com.rebuild.phoebe.domain.repository.EventTrackRepository;
import com.rebuild.phoebe.domain.service.AuditService;
import com.rebuild.phoebe.domain.service.QaService;
import com.rebuild.phoebe.domain.service.UnitService;
import com.rebuild.phoebe.domain.service.eventtrack.EventTrackCtx;
import com.rebuild.phoebe.simulator.cpt.CptService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

/** 问答发布到宝宝知道（审核通过回填 qid、删除同步）与埋点事件。 */
@SpringBootTest
@Transactional
class MediaSyncEventTrackTest extends TestSupport {
    @SpyBean BaobaoFacade baobaoFacade;
    @Autowired QaService qaService;
    @Autowired UnitService unitService;
    @Autowired AuditService auditService;
    @Autowired AuditTaskRepository auditTaskRepository;
    @Autowired EventTrackRepository eventTrackRepository;
    @Autowired CptService cpt;

    private QuestionAnswer newQa(String question) {
        asAdvertiser(1);
        UnitRequest ur = new UnitRequest();
        ur.setName("媒体单元" + System.nanoTime());
        ur.setBid(new BigDecimal("1.00"));
        Long unitId = unitService.create(1L, ur).getId();
        QaRequest r = new QaRequest();
        r.setQuestion(question);
        r.setAnswer(QaServiceTest.ANSWER);
        return qaService.create(unitId, r);
    }

    private void approve(Long qaId) {
        asAuditor();
        Long taskId = auditTaskRepository.findByTargetTypeAndTargetIdAndStatus(AuditTargetType.QA, qaId, AuditStatus.PENDING)
                .get(0).getId();
        auditService.approve(taskId, null);
    }

    @Test
    void approvedQaIsPublishedAndDeletedOnMedia() {
        QuestionAnswer qa = newQa("眼霜发布宝宝知道测试怎么选？");
        assertThat(qa.getQid()).isNull();
        approve(qa.getId());
        QuestionAnswer published = qaService.get(qa.getId());
        assertThat(published.getQid()).isNotNull();
        assertThat(published.getEncryptQid()).hasSize(32);

        asAdvertiser(1);
        qaService.delete(qa.getId());
        ArgumentCaptor<BaobaoRequest> captor = ArgumentCaptor.forClass(BaobaoRequest.class);
        verify(baobaoFacade).del(captor.capture());
        assertThat(captor.getValue().getQid()).isEqualTo(published.getQid());
        assertThat(captor.getValue().getRequestBody()).contains("act=delete").contains("qid=" + published.getQid());
    }

    @Test
    void mediaFailureDoesNotBlockApproval() {
        doThrow(new BaobaoZhidaoException("1001:service busy")).when(baobaoFacade).add(any());
        try {
            QuestionAnswer qa = newQa("眼霜发布失败测试怎么选？");
            approve(qa.getId());
            QuestionAnswer after = qaService.get(qa.getId());
            assertThat(after.getAuditStatus()).isEqualTo(AuditStatus.APPROVED);
            assertThat(after.getQid()).isNull();
        } finally {
            reset(baobaoFacade);
        }
    }

    @Test
    void traditionalConversionAndCptLockAreTracked() throws Exception {
        QuestionAnswer qa = newQa("眼霜應該怎麼挑選測試？");
        EventTrack pre = await(e -> EventTrackCtx.STAGE_PREPROCESS.equals(e.getEventStage())
                && e.getDetail().contains("眼霜應該怎麼挑選測試") && e.getDetail().contains(qa.getQuestion()));
        assertThat(pre.getEventType()).isEqualTo(EventTrackCtx.TYPE_IDEA);
        assertThat(pre.getAderId()).isEqualTo(1L);

        asAdvertiser(1);
        Long orderId = cpt.create(1L, "眼霜埋点测试", LocalDate.now(), LocalDate.now()).getId();
        EventTrack lock = await(e -> EventTrackCtx.STAGE_LOCK_DATE_RANGES.equals(e.getEventStage()) && orderId.equals(e.getBizId()));
        assertThat(lock.getEventType()).isEqualTo(EventTrackCtx.TYPE_CPT);
        assertThat(lock.getDetail()).contains("眼霜埋点测试");
    }

    /** 埋点异步写入，轮询等待。 */
    private EventTrack await(Predicate<EventTrack> p) throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            List<EventTrack> all = eventTrackRepository.findTop100ByOrderByIdDesc();
            Optional<EventTrack> hit = all.stream().filter(p).findFirst();
            if (hit.isPresent()) {
                return hit.get();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("event track not found");
    }
}
