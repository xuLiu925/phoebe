package com.rebuild.phoebe.domain.api.baobaozhidao;

/**
 * 宝宝知道问答发布接口（对应原项目 BaobaoFacade）：新增 / 修改 / 删除问题。
 */
public interface BaobaoFacade {

    BaobaoResponse.ResponseData add(BaobaoRequest req);

    BaobaoResponse.ResponseData update(BaobaoRequest req);

    BaobaoResponse.ResponseData del(BaobaoRequest req);
}
