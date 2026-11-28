package com.rebuild.phoebe.web.task;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * task 模式启动入口（phoebe.env=task 时生效，对应原项目 env=task）。
 * 参数格式：task &lt;taskName&gt; [args...]；执行完退出，失败退出码 -1 并发告警。
 */
@Slf4j
@Component
@ConditionalOnExpression("'${phoebe.env:web}'=='task'")
public class TaskCommandLineRunner implements CommandLineRunner {
    @Autowired
    private ApplicationContext ctx;
    @Autowired
    private TaskRunService taskRunService;

    @Override
    public void run(String... rawArgs) {
        List<String> args = Arrays.stream(rawArgs).filter(a -> !a.startsWith("--")).collect(Collectors.toList());
        if (!startupByTask(args)) {
            log.warn("task mode but no task given, usage: task <taskName> [args...]");
            return;
        }
        String taskName = args.get(1);
        int exitCode = 0;
        try {
            taskRunService.run(taskName, args.subList(2, args.size()).toArray(new String[0]));
        } catch (Exception e) {
            log.error("task {} failed: {}", taskName, e.getMessage());
            exitCode = -1;
        }
        int code = SpringApplication.exit(ctx, () -> 0);
        System.exit(exitCode != 0 ? exitCode : code);
    }

    static boolean startupByTask(List<String> args) {
        return args.size() >= 2 && "task".equals(args.get(0));
    }
}
