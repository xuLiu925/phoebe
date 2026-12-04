package com.rebuild.phoebe.web;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.lock.DistributedLock;
import com.rebuild.phoebe.domain.lock.RedisDistributedLock;
import com.rebuild.phoebe.domain.lock.TransactionalLocks;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 分布式锁：事务级持有、等待超时、可重入；Redis 实现（本机有 Redis 时才跑）；名单缓存的延迟双删。 */
@SpringBootTest
class DistributedLockTest extends TestSupport {
    @Autowired TransactionalLocks txLocks;
    @Autowired DistributedLock lock;
    @Autowired TransactionTemplate tx;
    @Autowired WhiteListService whiteListService;

    @Test
    void lockIsHeldUntilTransactionCommits() throws Exception {
        String key = "phoebe:lock:test:commit";
        CountDownLatch aLocked = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // A：拿到锁后事务继续执行 400ms 才提交
            Future<?> a = pool.submit(() -> tx.executeWithoutResult(s -> {
                txLocks.lockUntilTransactionEnd(key);
                aLocked.countDown();
                sleep(400);
            }));
            assertThat(aLocked.await(5, TimeUnit.SECONDS)).isTrue();
            // B：A 的方法体结束 ≠ 锁释放；必须等 A 提交后才能拿到
            long start = System.nanoTime();
            Future<Long> b = pool.submit(() -> tx.execute(s -> {
                txLocks.lockUntilTransactionEnd(key);
                return (System.nanoTime() - start) / 1_000_000;
            }));
            a.get(5, TimeUnit.SECONDS);
            assertThat(b.get(5, TimeUnit.SECONDS)).isGreaterThanOrEqualTo(300L);
            assertThat(lock.isLocked(key)).isFalse();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void waitTimeoutFailsFastAndLockIsReentrantInSameTransaction() throws Exception {
        String key = "phoebe:lock:test:busy";
        String token = lock.tryLock(key, Duration.ofSeconds(10), Duration.ZERO);
        try {
            assertThatThrownBy(() -> tx.executeWithoutResult(s ->
                    txLocks.lockUntilTransactionEnd(key, Duration.ofSeconds(10), Duration.ofMillis(200))))
                    .isInstanceOf(BizException.class).hasMessageContaining("稍后重试");
        } finally {
            lock.unlock(key, token);
        }
        tx.executeWithoutResult(s -> {
            txLocks.lockUntilTransactionEnd(key);
            txLocks.lockUntilTransactionEnd(key);
            assertThat(lock.isLocked(key)).isTrue();
        });
        assertThat(lock.isLocked(key)).isFalse();
        assertThatThrownBy(() -> txLocks.lockUntilTransactionEnd(key)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void wrongTokenCannotUnlockAndLockExpires() throws Exception {
        String key = "phoebe:lock:test:token";
        String token = lock.tryLock(key, Duration.ofMillis(300), Duration.ZERO);
        assertThat(lock.unlock(key, "other")).isFalse();
        assertThat(lock.tryLock(key, Duration.ofSeconds(1), Duration.ZERO)).isNull();
        Thread.sleep(400);
        String next = lock.tryLock(key, Duration.ofSeconds(1), Duration.ZERO);
        assertThat(next).isNotNull();
        // 过期后被别人拿到的锁，原持有者不能删
        assertThat(lock.unlock(key, token)).isFalse();
        assertThat(lock.unlock(key, next)).isTrue();
    }

    @Test
    void redisLockAgainstRealRedis() throws Exception {
        String host = System.getenv().getOrDefault("REDIS_HOST", "localhost");
        int port = Integer.parseInt(System.getenv().getOrDefault("REDIS_PORT", "6379"));
        LettuceConnectionFactory cf = new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port));
        cf.afterPropertiesSet();
        try {
            StringRedisTemplate redis = new StringRedisTemplate(cf);
            boolean up;
            try {
                up = "PONG".equals(redis.execute(c -> c.ping(), true));
            } catch (Exception e) {
                up = false;
            }
            Assumptions.assumeTrue(up, "Redis 不可用，跳过（设置 REDIS_HOST/REDIS_PORT 后可运行）");

            RedisDistributedLock rl = new RedisDistributedLock(redis);
            String key = "phoebe:lock:test:redis";
            redis.delete(key);
            String token = rl.tryLock(key, Duration.ofMillis(500), Duration.ZERO);
            assertThat(token).isNotNull();
            assertThat(redis.opsForValue().get(key)).isEqualTo(token);
            assertThat(redis.getExpire(key, TimeUnit.MILLISECONDS)).isBetween(1L, 500L);
            assertThat(rl.tryLock(key, Duration.ofSeconds(1), Duration.ofMillis(100))).isNull();
            assertThat(rl.unlock(key, "other")).isFalse();
            Thread.sleep(600);
            String next = rl.tryLock(key, Duration.ofSeconds(5), Duration.ZERO);
            assertThat(next).isNotNull();
            assertThat(rl.unlock(key, token)).isFalse();
            assertThat(rl.unlock(key, next)).isTrue();
            assertThat(rl.isLocked(key)).isFalse();
        } finally {
            cf.destroy();
        }
    }

    @Test
    void whitelistCacheIsNotPollutedByRolledBackWrite() {
        WhiteListType type = WhiteListType.HUABIAO_USER_ID_BLACKLIST;
        String value = "cache-test-998877";
        assertThat(whiteListService.isInWhiteList(value, type)).isFalse();
        // 事务内新增并读取（缓存回填 true），然后回滚
        tx.executeWithoutResult(s -> {
            whiteListService.add(type, value, "test");
            assertThat(whiteListService.isInWhiteList(value, type)).isTrue();
            s.setRollbackOnly();
        });
        // 事务结束后的第二次删除把未提交的 true 清掉
        assertThat(whiteListService.isInWhiteList(value, type)).isFalse();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
