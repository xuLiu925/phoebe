package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.entity.Creative;
import com.rebuild.phoebe.domain.entity.EnterpriseKnowledge;
import com.rebuild.phoebe.domain.entity.ImageAsset;
import com.rebuild.phoebe.domain.entity.MiddlePage;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.entity.Unit;
import com.rebuild.phoebe.domain.repository.CreativeRepository;
import com.rebuild.phoebe.domain.repository.EnterpriseKnowledgeRepository;
import com.rebuild.phoebe.domain.repository.ImageAssetRepository;
import com.rebuild.phoebe.domain.repository.MiddlePageRepository;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.repository.UnitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 数据归属校验：广告主只能操作本账户数据；未代登录的管理员与系统调用（无上下文）不受限。
 */
@Component
@RequiredArgsConstructor
public class Guard {
    private final PlanRepository planRepository;
    private final UnitRepository unitRepository;
    private final QuestionAnswerRepository qaRepository;
    private final CreativeRepository creativeRepository;
    private final MiddlePageRepository middlePageRepository;
    private final EnterpriseKnowledgeRepository knowledgeRepository;
    private final ImageAssetRepository imageRepository;

    public void check(Long ownerAccountId) {
        UserContext.CurrentUser u = UserContext.get();
        if (u == null) {
            return;
        }
        if (u.accountId() == null && u.role() != UserContext.Role.ADVERTISER) {
            return;
        }
        if (!Objects.equals(u.accountId(), ownerAccountId)) {
            throw BizException.forbidden();
        }
    }

    public Plan plan(Long id) {
        Plan p = planRepository.findById(id).orElse(null);
        if (p == null) {
            throw BizException.notFound("计划");
        }
        check(p.getAccountId());
        return p;
    }

    public Unit unit(Long id) {
        Unit u = unitRepository.findById(id).orElse(null);
        if (u == null) {
            throw BizException.notFound("单元");
        }
        check(u.getAccountId());
        return u;
    }

    public QuestionAnswer qa(Long id) {
        QuestionAnswer q = qaRepository.findById(id).orElse(null);
        if (q == null) {
            throw BizException.notFound("问答");
        }
        check(q.getAccountId());
        return q;
    }

    public Creative creative(Long id) {
        Creative c = creativeRepository.findById(id).orElse(null);
        if (c == null) {
            throw BizException.notFound("创意");
        }
        check(c.getAccountId());
        return c;
    }

    public MiddlePage middlePage(Long id) {
        MiddlePage m = middlePageRepository.findById(id).orElse(null);
        if (m == null) {
            throw BizException.notFound("中间页");
        }
        check(m.getAccountId());
        return m;
    }

    public EnterpriseKnowledge knowledge(Long id) {
        EnterpriseKnowledge k = knowledgeRepository.findById(id).orElse(null);
        if (k == null) {
            throw BizException.notFound("企业知识");
        }
        check(k.getAccountId());
        return k;
    }

    public ImageAsset image(Long id) {
        ImageAsset i = imageRepository.findById(id).orElse(null);
        if (i == null) {
            throw BizException.notFound("图片");
        }
        check(i.getAccountId());
        return i;
    }
}
