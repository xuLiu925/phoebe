# Redis 使用说明

> 原项目用公司内部 Redis 客户端做缓存和锁（docs/03 B8、J31、J44 [C]）：CPT 问题锁定时段以清洗后的标题为 key，质量分更新锁 key = `aderId_ideaId`、10 秒过期。
> 重建版用 Spring Data Redis 实现同样的用途；默认不依赖 Redis，`redis` profile 打开。

## 1. 开关

| 模式 | 启动参数 | 锁 | 缓存 |
|---|---|---|---|
| 默认（单实例） | `--spring.profiles.active=h2` 或 `mysql` | `LocalDistributedLock`（进程内存） | `spring.cache.type=simple`（进程内存） |
| Redis（多实例必须） | `--spring.profiles.active=mysql,redis` | `RedisDistributedLock` | `spring.cache.type=redis` |

连接参数：`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`。切换逻辑在 `RedisSupportConfig`（按 `phoebe.redis.enabled` 选 Bean）。

## 2. 分布式锁

### 2.1 实现（`RedisDistributedLock`）

| 步骤 | 命令 | 为什么 |
|---|---|---|
| 加锁 | `SET key token NX PX ttl` | 一条命令完成"不存在才写 + 过期时间"。分两步 `SETNX` + `EXPIRE` 时，进程在中间挂掉会留下永不过期的锁 |
| 解锁 | Lua：`GET` 比较 token 再 `DEL` | 防止误删：A 的锁过期 → B 拿到 → A 执行完去 `DEL`，会把 B 的锁删掉。Lua 在 Redis 里原子执行 |
| 等待 | 每 50ms 重试，直到 wait 超时 | 超时返回 null，由业务决定报错还是重试 |

没有做的（以及为什么能接受）：

- **自动续期（Redisson 看门狗）**：临界区只有几次数据库读写，ttl 30 秒远大于耗时；超时会在日志里打 `lock expired before transaction end`。
- **可重入**：用 `TransactionalLocks` 在事务内做了 key 级别的去重，够用。
- **主从切换丢锁（RedLock）**：锁只是第一道防线，写库前还有业务校验兜底。

### 2.2 用在哪里

| 场景 | key | ttl / 等待 | 持有范围 |
|---|---|---|---|
| 问答质量分更新（`UpdateQaQualityListener`） | `phoebe:lock:qa-quality:{aderId}_{ideaId}` | 10s / 10.1s | 单条问答的计算 + 写回 |
| CPT 词冲突检查 + 写排期（`CptQuestionLockService.lockKeyword`） | `phoebe:lock:cpt-keyword:{清洗后的词}` | 30s / 3s | **到事务提交或回滚之后** |

### 2.3 为什么 CPT 词锁要持有到事务结束（`TransactionalLocks`）

"同一个词同一天只卖给一家"是读后写：先查这个词已占用的时段，没冲突再写排期。

```
请求 A：检查（无冲突） → 写排期 → 释放锁 ───────→ 提交
请求 B：                         拿到锁 → 检查（读不到 A 未提交的排期，无冲突）→ 写排期 → 提交
结果：同一个词同一天卖给了两家
```

在方法里 `finally` 释放锁不够：锁放开时 A 的事务还没提交。所以加锁后注册 `TransactionSynchronization`，在 `afterCompletion` 里释放。测试 `DistributedLockTest.lockIsHeldUntilTransactionCommits` 验证：A 的方法体结束后仍持有锁，B 要等到 A 提交才能拿到。

同一事务里对同一个词重复加锁会直接跳过（批量复制问答时同一个词可能出现多次），避免自己等自己。

## 3. 缓存

### 3.1 缓存了什么

名单（白名单 / 黑名单）：读多写少。CPT 下单、可售卖词查询、华表巡检任务都要查。

| 方法 | key | TTL |
|---|---|---|
| `WhiteListService.isInWhiteList(value, type)` | `phoebe:cache:whitelist::has:{类型}:{值}` | 10 分钟 |
| `WhiteListService.getWhiteListValues(type)` | `phoebe:cache:whitelist::values:{类型}` | 10 分钟 |

值用 JSON 存（`GenericJackson2JsonRedisSerializer`），`redis-cli get` 可以直接看。

### 3.2 一致性：延迟双删

名单新增或删除时：

1. 写库后**立即**清缓存。
2. 再登记一个事务回调，**事务结束后**再清一次。

只做第 1 步的问题：事务还没提交时，另一个请求读到旧值并回填缓存；或者本事务里读到未提交的新值回填，随后回滚，缓存里就留下了不存在的数据。测试 `DistributedLockTest.whitelistCacheIsNotPollutedByRolledBackWrite` 覆盖了回滚的情况。

TTL 10 分钟是最后的兜底：就算两次删除都失败，最多 10 分钟后自动纠正。

### 3.3 常见追问

- **缓存穿透**（查不存在的 key 打到数据库）：名单查询的结果是 true/false，false 也会缓存，所以不存在的值不会反复查库。
- **缓存击穿 / 雪崩**：名单数据量小、查库快，TTL 统一 10 分钟问题不大；数据量大时给 TTL 加随机偏移，热点 key 用互斥锁重建。
- **为什么不缓存 CPT 已占用时段？** 冲突检查要求强一致，读缓存可能漏掉刚写入的排期导致超卖；这里靠词锁 + 查库保证正确性，缓存只用在能容忍短暂不一致的地方。

## 4. 验证记录（2026-12-05，R730）

- `DistributedLockTest` 5 个用例全部通过，其中 `redisLockAgainstRealRedis` 连真实 Redis 7（`REDIS_HOST/REDIS_PORT` 指向 R730 上的容器），验证了 NX、PX 过期、错误 token 不能解锁、过期后被别人拿到的锁原持有者删不掉。
- docker compose 双实例环境（Nginx → app1/app2 → MySQL + Redis）：调用可售卖词查询后 Redis 出现 `phoebe:cache:whitelist::values:CPT_SHORT_KEYWORD_WHITE`（值为 `["java.util.ArrayList",["SK"]]`，TTL 600 秒）；管理员新增名单后 `phoebe:cache:*` 全部清空。
