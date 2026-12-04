package com.rebuild.phoebe.domain.lock;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Redis 锁：
 * <ul>
 *   <li>加锁：{@code SET key token NX PX ttl}，一条命令完成"不存在才写 + 过期时间"，不会出现 SETNX 成功但 EXPIRE 没执行的死锁</li>
 *   <li>解锁：Lua 脚本"GET 比较 token 再 DEL"，在 Redis 内原子执行，避免误删已过期后被别人拿到的锁</li>
 *   <li>等待：自旋重试直到 wait 超时</li>
 * </ul>
 * 没做的：自动续期（Redisson 看门狗）、可重入、主从切换下的锁丢失（RedLock）。
 * 业务侧通过"ttl 远大于临界区耗时 + 写库前有唯一约束/状态校验兜底"来规避，见 docs/09-Redis使用说明.md。
 */
public class RedisDistributedLock implements DistributedLock {
    private static final long RETRY_INTERVAL_MILLIS = 50;

    /** 解锁脚本（Java 15+ 文本块）：token 一致才删除。 */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('get', KEYS[1]) == ARGV[1] then
                return redis.call('del', KEYS[1])
            else
                return 0
            end
            """, Long.class);

    private final StringRedisTemplate redis;

    public RedisDistributedLock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public String tryLock(String key, Duration ttl, Duration wait) throws InterruptedException {
        String token = UUID.randomUUID().toString();
        long deadline = System.currentTimeMillis() + wait.toMillis();
        while (true) {
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, token, ttl))) {
                return token;
            }
            long now = System.currentTimeMillis();
            if (now >= deadline) {
                return null;
            }
            Thread.sleep(Math.min(RETRY_INTERVAL_MILLIS, Math.max(1, deadline - now)));
        }
    }

    @Override
    public boolean unlock(String key, String token) {
        if (token == null) {
            return false;
        }
        Long n = redis.execute(UNLOCK_SCRIPT, List.of(key), token);
        return n != null && n > 0;
    }

    @Override
    public boolean isLocked(String key) {
        return Boolean.TRUE.equals(redis.hasKey(key));
    }
}
