package com.rebuild.phoebe.domain.api.baobaozhidao;

import lombok.Data;

/** 宝宝知道返回：errno=0 成功；data.qid 为问题 id，data.questionid 为对外的加密问题 id。 */
@Data
public class BaobaoResponse {
    private Integer errno;
    private String errstr;
    private ResponseData data;

    @Data
    public static class ResponseData {
        private Long qid;
        private String questionid;
    }
}
