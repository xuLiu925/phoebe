package com.rebuild.phoebe.domain.lock;

import java.time.Duration;

/**
 * 互斥锁（原项目用内部 Redis 客户端实现 [C]）。
 * <ul>
 *   <li>{@link LocalDistributedLock}：单进程内存实现，默认（H2 演示、单实例部署）</li>
 *   <li>{@link RedisDistributedLock}：Redis 实现，redis profile 启用，多实例部署时必须用它</li>
 * </ul>
 * 加锁返回随机 token，解锁时校验 token，避免误删别人的锁（锁过期后被他人重新获得的情况）。
 */
public interface DistributedLock {

    /** 锁 key 统一前缀。 */
    String KEY_PREFIX = "phoebe:lock:";

    /**
     * 尝试加锁，最多等待 wait。
     *
     * @param ttl 锁自动过期时间（进程崩溃也不会死锁）
     * @return 成功返回 token；等待超时返回 null
     */
    String tryLock(String key, Duration ttl, Duration wait) throws InterruptedException;

    /** 只有 token 匹配时才释放，返回是否释放成功。 */
    boolean unlock(String key, String token);

    boolean isLocked(String key);
}
