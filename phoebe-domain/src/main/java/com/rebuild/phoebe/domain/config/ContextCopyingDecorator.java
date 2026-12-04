package com.rebuild.phoebe.domain.config;

import com.rebuild.phoebe.common.UserContext;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

import java.util.Map;

/**
 * 把提交任务的线程上的上下文带到执行线程：登录用户（{@link UserContext}，ThreadLocal）和日志 MDC。
 * <p>
 * ThreadLocal 不会跨线程传递，不处理的话异步任务里拿不到当前用户（creator/updater 变成 system、权限判断失效）。
 * <p>
 * 执行完<b>恢复</b>执行线程原来的上下文，而不是简单 clear：
 * <ul>
 *   <li>池线程会被复用，不恢复的话下一个任务会读到上一个任务的用户（串号）</li>
 *   <li>队列满走 CallerRunsPolicy 时任务在提交线程上执行，直接 clear 会把调用方自己的登录信息清掉</li>
 * </ul>
 */
public class ContextCopyingDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        UserContext.CurrentUser user = UserContext.get();
        Map<String, String> mdc = MDC.getCopyOfContextMap();
        return () -> {
            UserContext.CurrentUser previousUser = UserContext.get();
            Map<String, String> previousMdc = MDC.getCopyOfContextMap();
            apply(user, mdc);
            try {
                runnable.run();
            } finally {
                apply(previousUser, previousMdc);
            }
        };
    }

    private static void apply(UserContext.CurrentUser user, Map<String, String> mdc) {
        if (user == null) {
            UserContext.clear();
        } else {
            UserContext.set(user);
        }
        if (mdc == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(mdc);
        }
    }
}
