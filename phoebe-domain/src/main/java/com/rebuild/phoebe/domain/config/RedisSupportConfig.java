package com.rebuild.phoebe.domain.config;

import com.rebuild.phoebe.domain.lock.DistributedLock;
import com.rebuild.phoebe.domain.lock.LocalDistributedLock;
import com.rebuild.phoebe.domain.lock.RedisDistributedLock;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;

/**
 * 锁与缓存的两套实现，按 phoebe.redis.enabled 切换：
 * <ul>
 *   <li>false（默认）：内存锁 + 内存缓存（spring.cache.type=simple），不需要 Redis</li>
 *   <li>true（redis profile）：Redis 锁 + Redis 缓存（spring.cache.type=redis，值存 JSON，redis-cli 可直接看）</li>
 * </ul>
 */
@Configuration
@EnableCaching
public class RedisSupportConfig {
    /** 缓存名：名单（白名单 / 黑名单）。 */
    public static final String CACHE_WHITELIST = "whitelist";

    @Bean
    @ConditionalOnProperty(name = "phoebe.redis.enabled", havingValue = "true")
    public DistributedLock redisDistributedLock(StringRedisTemplate redis) {
        return new RedisDistributedLock(redis);
    }

    @Bean
    @ConditionalOnProperty(name = "phoebe.redis.enabled", havingValue = "false", matchIfMissing = true)
    public DistributedLock localDistributedLock() {
        return new LocalDistributedLock();
    }

    @Bean
    public RedisCacheManagerBuilderCustomizer phoebeRedisCacheCustomizer() {
        return builder -> builder.cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("phoebe:cache:")
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues()
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new GenericJackson2JsonRedisSerializer())));
    }
}
