package com.rebuild.phoebe.web;

import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.config.ContextCopyingDecorator;
import com.rebuild.phoebe.domain.config.ThreadPoolConfig;
import com.rebuild.phoebe.domain.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** 线程池：有界配置、上下文传递与恢复、拒绝策略、报表并行与串行结果一致。 */
@SpringBootTest
class ThreadPoolTest extends TestSupport {
    @Autowired @Qualifier("phoebeAsyncExecutor") ThreadPoolTaskExecutor asyncExecutor;
    @Autowired @Qualifier("reportExecutor") ThreadPoolTaskExecutor reportExecutor;
    @Autowired @Qualifier("alertExecutor") ThreadPoolTaskExecutor alertExecutor;
    @Autowired ThreadPoolConfig threadPoolConfig;
    @Autowired ReportService reportService;
    @Autowired TransactionTemplate tx;

    @Test
    void poolsAreBoundedAndAsyncUsesPhoebePool() {
        assertThat(asyncExecutor.getThreadPoolExecutor().getQueue().remainingCapacity()).isEqualTo(500);
        assertThat(asyncExecutor.getMaxPoolSize()).isEqualTo(8);
        assertThat(asyncExecutor.getThreadPoolExecutor().getRejectedExecutionHandler())
                .isInstanceOf(ThreadPoolExecutor.CallerRunsPolicy.class);
        assertThat(reportExecutor.getThreadPoolExecutor().getQueue().remainingCapacity()).isLessThanOrEqualTo(200);
        assertThat(threadPoolConfig.getAsyncExecutor()).isSameAs(asyncExecutor);
    }

    @Test
    void userContextIsCopiedToWorkerAndNotLeakedToNextTask() throws Exception {
        asAdvertiser(1);
        AtomicReference<Long> seen = new AtomicReference<>();
        AtomicReference<String> thread = new AtomicReference<>();
        asyncExecutor.submit(() -> {
            seen.set(UserContext.get().accountId());
            thread.set(Thread.currentThread().getName());
        }).get(5, TimeUnit.SECONDS);
        assertThat(seen.get()).isEqualTo(1L);
        assertThat(thread.get()).startsWith("phoebe-async-");

        // 没登录的线程提交的任务，复用同一批池线程时不能读到上一个任务的用户
        UserContext.clear();
        AtomicReference<Object> leaked = new AtomicReference<>("unset");
        asyncExecutor.submit(() -> leaked.set(UserContext.get())).get(5, TimeUnit.SECONDS);
        assertThat(leaked.get()).isNull();
    }

    @Test
    void callerRunsKeepsCallerContext() throws Exception {
        // 1 个线程 + 1 个队列位：第 3 个任务被拒绝，由提交线程自己执行
        ThreadPoolTaskExecutor tiny = new ThreadPoolTaskExecutor();
        tiny.setCorePoolSize(1);
        tiny.setMaxPoolSize(1);
        tiny.setQueueCapacity(1);
        tiny.setThreadNamePrefix("tiny-");
        tiny.setTaskDecorator(new ContextCopyingDecorator());
        tiny.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        tiny.initialize();
        try {
            CountDownLatch release = new CountDownLatch(1);
            List<String> threads = new CopyOnWriteArrayList<>();
            asAdvertiser(2);
            tiny.execute(() -> await(release));
            tiny.execute(() -> threads.add(Thread.currentThread().getName()));
            tiny.execute(() -> threads.add(Thread.currentThread().getName() + "@" + UserContext.get().accountId()));
            // 第 3 个任务已在当前线程同步执行完
            assertThat(threads).containsExactly(Thread.currentThread().getName() + "@2");
            // 任务结束后恢复的是调用方原来的上下文，而不是被清空
            assertThat(UserContext.get()).isNotNull();
            assertThat(UserContext.get().accountId()).isEqualTo(2L);
            release.countDown();
        } finally {
            tiny.shutdown();
        }
    }

    @Test
    void alertQueueDropsOldestWhenFull() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        long before = threadPoolConfig.droppedAlerts();
        alertExecutor.execute(() -> {
            started.countDown();
            await(release);
        });
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        int capacity = alertExecutor.getThreadPoolExecutor().getQueue().remainingCapacity();
        for (int i = 0; i < capacity + 3; i++) {
            alertExecutor.execute(() -> { });
        }
        release.countDown();
        // 其它测试也可能同时发告警，所以是"至少"
        assertThat(threadPoolConfig.droppedAlerts() - before).isGreaterThanOrEqualTo(3);
    }

    @Test
    void parallelReportEqualsSerialReport() {
        LocalDate to = LocalDate.now();
        LocalDate from = to.minusDays(7);
        // 不在事务里：明细和趋势并行查询
        Map<String, Object> parallel = reportService.report(1L, ReportService.Level.PLAN, from, to, null, null, null,
                ReportService.Flow.ALL, false);
        // 在事务里：串行
        Map<String, Object> serial = tx.execute(s -> reportService.report(1L, ReportService.Level.PLAN, from, to, null, null, null,
                ReportService.Flow.ALL, false));
        assertThat(parallel).isEqualTo(serial);
        assertThat((List<?>) parallel.get("trend")).hasSize(8);

        Map<String, Object> mpParallel = reportService.report(1L, ReportService.Level.MIDDLE_PAGE, from, to, null, null, null);
        Map<String, Object> mpSerial = tx.execute(s -> reportService.report(1L, ReportService.Level.MIDDLE_PAGE, from, to, null, null, null));
        assertThat(mpParallel).isEqualTo(mpSerial);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
