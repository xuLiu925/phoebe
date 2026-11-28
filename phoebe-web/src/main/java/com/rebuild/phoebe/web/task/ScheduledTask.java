package com.rebuild.phoebe.web.task;

/**
 * 定时任务接口。
 * <p>
 * 与原项目一致：定时任务不在 Web 进程里跑，由 crontab 以 task 模式启动同一个 jar 执行一次后退出：
 * <pre>java -jar phoebe.jar --spring.profiles.active=h2,task task &lt;beanName&gt; [args...]</pre>
 * bean 名即任务名（类名首字母小写）。管理后台也可以手动触发（运维 → 定时任务）。
 */
public interface ScheduledTask {

    void execute(String[] args);

    /** 任务说明，管理后台展示用。 */
    default String description() {
        return "";
    }
}
