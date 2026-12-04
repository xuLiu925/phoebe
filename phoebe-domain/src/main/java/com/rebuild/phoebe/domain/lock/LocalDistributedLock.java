package com.rebuild.phoebe.domain.lock;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 单进程内存锁：ConcurrentHashMap.compute 保证"判断 + 写入"原子，语义与 Redis SET NX PX 一致。 */
public class LocalDistributedLock implements DistributedLock {
    private static final long RETRY_INTERVAL_MILLIS = 50;

    private record LockValue(String token, long expireAt) {
    }

    private final ConcurrentHashMap<String, LockValue> locks = new ConcurrentHashMap<>();

    @Override
    public String tryLock(String key, Duration ttl, Duration wait) throws InterruptedException {
        String token = UUID.randomUUID().toString();
        long deadline = System.currentTimeMillis() + wait.toMillis();
        while (true) {
            long now = System.currentTimeMillis();
            LockValue mine = new LockValue(token, now + ttl.toMillis());
            LockValue cur = locks.compute(key, (k, v) -> v == null || v.expireAt() < now ? mine : v);
            if (cur == mine) {
                return token;
            }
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
        boolean[] removed = {false};
        locks.computeIfPresent(key, (k, v) -> {
            if (token.equals(v.token())) {
                removed[0] = true;
                return null;
            }
            return v;
        });
        return removed[0];
    }

    @Override
    public boolean isLocked(String key) {
        LockValue v = locks.get(key);
        return v != null && v.expireAt() >= System.currentTimeMillis();
    }
}
