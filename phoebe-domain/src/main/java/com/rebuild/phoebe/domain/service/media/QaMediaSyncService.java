package com.rebuild.phoebe.domain.service.media;

import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoFacade;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoProperties;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoRequest;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoResponse;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.service.hialert.HiAlertType;
import com.rebuild.phoebe.domain.service.hialert.PhoebeWarningAlertHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 问答发布到知识媒体（宝宝知道）。
 * <ul>
 *   <li>问答审核通过：还没有 qid 时新增问题，回填 qid / encryptQid；已有 qid（内容改过重新通过）时更新</li>
 *   <li>问答删除：有 qid 时删除媒体上的问题</li>
 * </ul>
 * 调用失败只告警，不影响审核与删除本身（时机为重建推测 [I]）。
 */
@Slf4j
@Service
public class QaMediaSyncService {
    @Autowired
    private BaobaoFacade baobaoFacade;
    @Autowired
    private BaobaoProperties props;
    @Autowired
    private PhoebeWarningAlertHelper hiWarningAlert;

    /** 审核通过后同步；返回是否修改了 qa（调用方负责保存）。 */
    public boolean syncApproved(QuestionAnswer qa) {
        try {
            if (qa.getQid() == null) {
                BaobaoRequest req = BaobaoRequest.of(BaobaoRequest.ADD, props);
                req.setTitle(qa.getQuestion());
                req.setContent(qa.getAnswer());
                BaobaoResponse.ResponseData data = baobaoFacade.add(req);
                qa.setQid(data.getQid());
                qa.setEncryptQid(data.getQuestionid());
                return true;
            }
            BaobaoRequest req = BaobaoRequest.of(BaobaoRequest.UPDATE, props);
            req.setQid(qa.getQid());
            req.setTitle(qa.getQuestion());
            req.setContent(qa.getAnswer());
            baobaoFacade.update(req);
            return false;
        } catch (Exception e) {
            log.error("sync qa {} to baobao failed", qa.getId(), e);
            hiWarningAlert.asyncSendByType(HiAlertType.DEFAULT, "问答同步宝宝知道失败，qaId: " + qa.getId() + "，" + e.getMessage());
            return false;
        }
    }

    public void syncDeleted(QuestionAnswer qa) {
        if (qa.getQid() == null) {
            return;
        }
        try {
            BaobaoRequest req = BaobaoRequest.of(BaobaoRequest.DEL, props);
            req.setQid(qa.getQid());
            baobaoFacade.del(req);
        } catch (Exception e) {
            log.error("delete qa {} from baobao failed", qa.getId(), e);
            hiWarningAlert.asyncSendByType(HiAlertType.DEFAULT, "宝宝知道删除问题失败，qid: " + qa.getQid() + "，" + e.getMessage());
        }
    }
}
