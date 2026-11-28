package com.rebuild.phoebe.domain.common.utils;

import com.rebuild.phoebe.domain.entity.MailLog;
import com.rebuild.phoebe.domain.repository.MailLogRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 邮件工具。重建版不连接 SMTP：邮件写入发件箱表 pb_mail_log 并打日志，管理后台可查看。
 */
@Slf4j
@Component
public class MailUtils {
    @Autowired
    private MailLogRepository mailLogRepository;

    public void sendHtmlMail(String from, List<String> to, String title, String htmlContent) {
        MailLog mail = new MailLog();
        mail.setMailFrom(from);
        mail.setMailTo(String.join(",", to));
        mail.setTitle(title);
        mail.setContent(htmlContent);
        mailLogRepository.save(mail);
        log.info("mail saved to outbox, id: {}, to: {}, title: {}", mail.getId(), to, title);
    }
}
