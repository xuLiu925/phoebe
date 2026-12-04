package com.rebuild.phoebe.domain.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 线程池（取代 Spring Boot 默认的无界 applicationTaskExecutor 和 Executors 工厂方法）。
 * <table>
 *   <tr><th>池</th><th>用途</th><th>拒绝策略</th></tr>
 *   <tr><td>phoebeAsyncExecutor</td><td>@Async 默认</td><td>CallerRuns：不丢任务，队列满时由提交线程自己执行，形成背压</td></tr>
 *   <tr><td>reportExecutor</td><td>报表并行查询</td><td>CallerRuns：退化成串行，结果不变</td></tr>
 *   <tr><td>alertExecutor</td><td>告警发送</td><td>丢弃最旧的并计数：告警尽力而为，不能反过来拖慢业务</td></tr>
 * </table>
 * 三个池都：有界队列、线程名带前缀（jstack / 日志能看出是谁）、复制登录用户与 MDC、停机时等待任务完成。
 * 监控：actuator 自动给 ThreadPoolTaskExecutor 注册 executor.* 指标（/actuator/metrics/executor.queued?tag=name:reportExecutor）。
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(ThreadPoolProperties.class)
public class ThreadPoolConfig implements AsyncConfigurer {
    private final ThreadPoolProperties props;
    private final AtomicLong droppedAlerts = new AtomicLong();

    public ThreadPoolConfig(ThreadPoolProperties props) {
        this.props = props;
    }

    /** 命名为 taskExecutor：@Async 未指定池名时按这个名字找。 */
    @Bean(name = {"phoebeAsyncExecutor", "taskExecutor"})
    @Primary
    public ThreadPoolTaskExecutor phoebeAsyncExecutor() {
        return build(props.getAsync(), "phoebe-async-", new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Bean
    public ThreadPoolTaskExecutor reportExecutor() {
        return build(props.getReport(), "phoebe-report-", new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Bean
    public ThreadPoolTaskExecutor alertExecutor() {
        RejectedExecutionHandler dropOldest = (r, executor) -> {
            long n = droppedAlerts.incrementAndGet();
            log.warn("alert queue full, dropped oldest alert, total dropped: {}", n);
            if (!executor.isShutdown()) {
                executor.getQueue().poll();
                executor.execute(r);
            }
        };
        return build(props.getAlert(), "phoebe-alert-", dropOldest);
    }

    @Override
    public Executor getAsyncExecutor() {
        return phoebeAsyncExecutor();
    }

    /** @Async void 方法抛出的异常没有调用方接收，默认只打一行 debug 日志就丢了；这里统一记 error。 */
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (ex, method, params) -> log.error("async method {}.{} failed",
                method.getDeclaringClass().getSimpleName(), method.getName(), ex);
    }

    public long droppedAlerts() {
        return droppedAlerts.get();
    }

    private static ThreadPoolTaskExecutor build(ThreadPoolProperties.Pool p, String prefix, RejectedExecutionHandler rejected) {
        ThreadPoolTaskExecutor e = new ThreadPoolTaskExecutor();
        e.setCorePoolSize(p.getCoreSize());
        e.setMaxPoolSize(p.getMaxSize());
        e.setQueueCapacity(p.getQueueCapacity());
        e.setKeepAliveSeconds(p.getKeepAliveSeconds());
        e.setThreadNamePrefix(prefix);
        e.setRejectedExecutionHandler(rejected);
        e.setTaskDecorator(new ContextCopyingDecorator());
        e.setWaitForTasksToCompleteOnShutdown(true);
        e.setAwaitTerminationSeconds(p.getAwaitTerminationSeconds());
        return e;
    }
}
