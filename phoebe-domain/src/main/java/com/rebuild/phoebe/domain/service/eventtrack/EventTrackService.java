package com.rebuild.phoebe.domain.service.eventtrack;

import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.entity.EventTrack;
import com.rebuild.phoebe.domain.repository.EventTrackRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * 埋点服务：异步写入，失败只打日志，不影响业务（原项目发到埋点平台的 MQ）。
 */
@Slf4j
@Service
public class EventTrackService {
    @Autowired
    private EventTrackRepository eventTrackRepository;

    @Async
    public void sendEventTrackCtx(EventTrackCtx ctx) {
        try {
            EventTrack e = new EventTrack();
            e.setProductLine(ctx.getProductLine());
            e.setEventType(ctx.getEventType());
            e.setEventStage(ctx.getEventStage());
            e.setAderId(ctx.getAderId());
            e.setBizId(ctx.getBizId() == null ? 0L : ctx.getBizId());
            String detail = JsonUtils.toJson(ctx.getDetail());
            e.setDetail(detail.length() > 2000 ? detail.substring(0, 2000) : detail);
            eventTrackRepository.save(e);
            log.info("event track: {}", JsonUtils.toJson(ctx));
        } catch (Exception ex) {
            log.error("send event track failed: {}", JsonUtils.toJson(ctx), ex);
        }
    }
}
