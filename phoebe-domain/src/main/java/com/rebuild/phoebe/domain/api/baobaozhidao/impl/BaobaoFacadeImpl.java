package com.rebuild.phoebe.domain.api.baobaozhidao.impl;

import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoFacade;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoProperties;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoRequest;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoResponse;
import com.rebuild.phoebe.domain.api.baobaozhidao.BaobaoZhidaoException;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.lang3.Validate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 宝宝知道对接实现。mock 模式返回随机问题 id；否则以表单 POST 调用配置的地址。
 * errno != 0 或调用异常都抛 BaobaoZhidaoException，由调用方决定是否告警重试。
 */
@Slf4j
@Service
public class BaobaoFacadeImpl implements BaobaoFacade {
    private static final String FORM_CONTENT_TYPE = "application/x-www-form-urlencoded";

    @Autowired
    private BaobaoProperties props;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Override
    public BaobaoResponse.ResponseData add(BaobaoRequest req) {
        Validate.notNull(req);
        Validate.isTrue(BaobaoRequest.ADD.equals(req.getAct()));
        log.info("send add to baobao:{}", JsonUtils.toJson(req));
        if (props.isMock()) {
            BaobaoResponse.ResponseData data = new BaobaoResponse.ResponseData();
            data.setQid(ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L));
            data.setQuestionid(DigestUtils.md5Hex(data.getQid() + "mock"));
            return data;
        }
        return post(req, "add");
    }

    @Override
    public BaobaoResponse.ResponseData update(BaobaoRequest req) {
        Validate.notNull(req);
        Validate.isTrue(BaobaoRequest.UPDATE.equals(req.getAct()));
        Validate.notNull(req.getQid());
        log.info("send update to baobao:{}", JsonUtils.toJson(req));
        if (props.isMock()) {
            BaobaoResponse.ResponseData data = new BaobaoResponse.ResponseData();
            data.setQid(req.getQid());
            return data;
        }
        return post(req, "update");
    }

    @Override
    public BaobaoResponse.ResponseData del(BaobaoRequest req) {
        Validate.notNull(req);
        Validate.isTrue(BaobaoRequest.DEL.equals(req.getAct()));
        Validate.notNull(req.getQid());
        log.info("send delete to baobao:{}", JsonUtils.toJson(req));
        if (props.isMock()) {
            BaobaoResponse.ResponseData data = new BaobaoResponse.ResponseData();
            data.setQid(req.getQid());
            return data;
        }
        return post(req, "delete");
    }

    private BaobaoResponse.ResponseData post(BaobaoRequest req, String action) {
        BaobaoResponse response;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(props.getHost() + props.getPath()))
                    .timeout(Duration.ofMillis(props.getTimeoutMillis()))
                    .header("Content-Type", FORM_CONTENT_TYPE)
                    .POST(HttpRequest.BodyPublishers.ofString(req.getRequestBody()))
                    .build();
            String body = httpClient.send(request, HttpResponse.BodyHandlers.ofString()).body();
            response = JsonUtils.fromJson(body, BaobaoResponse.class);
            log.info("baobao {} response:{}", action, body);
        } catch (Exception e) {
            log.error("invoke baobaozhidao {} failed.", action, e);
            throw new BaobaoZhidaoException(e);
        }
        if (response == null) {
            throw new BaobaoZhidaoException("baobaozhidao " + action + " error");
        }
        if (response.getErrno() != null && response.getErrno() == 0) {
            return response.getData();
        }
        throw new BaobaoZhidaoException(response.getErrno() + ":" + response.getErrstr());
    }
}
