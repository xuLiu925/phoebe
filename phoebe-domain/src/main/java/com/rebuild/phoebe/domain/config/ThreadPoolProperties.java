package com.rebuild.phoebe.domain.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 线程池参数（application.yml：phoebe.thread-pool.*）。
 * <p>
 * 所有池都是<b>有界队列</b>：无界队列（Executors.newFixedThreadPool / newSingleThreadExecutor、
 * Spring Boot 默认 applicationTaskExecutor 的 Integer.MAX_VALUE 队列）在下游变慢时会无限堆积任务，最后 OOM，
 * 而且 maxPoolSize 永远不会生效（队列满了才会扩到 max）。
 */
@Data
@ConfigurationProperties(prefix = "phoebe.thread-pool")
public class ThreadPoolProperties {
    /** @Async 默认池：事务提交后的异步事件（质量分、计划前链、埋点）。IO 为主（读写库）。 */
    private Pool async = new Pool(4, 8, 500);
    /** 报表并行查询池：一次报表请求的明细和趋势两条聚合 SQL 并行。 */
    private Pool report = new Pool(8, 16, 200);
    /** 告警池：单线程顺序发送，队列满丢最旧的（告警是尽力而为，不能拖垮业务）。 */
    private Pool alert = new Pool(1, 1, 1000);

    @Data
    public static class Pool {
        private int coreSize;
        private int maxSize;
        private int queueCapacity;
        private int keepAliveSeconds = 60;
        /** 停机时等待已提交任务执行完的最长时间。 */
        private int awaitTerminationSeconds = 20;

        public Pool() {
        }

        public Pool(int coreSize, int maxSize, int queueCapacity) {
            this.coreSize = coreSize;
            this.maxSize = maxSize;
            this.queueCapacity = queueCapacity;
        }
    }
}
