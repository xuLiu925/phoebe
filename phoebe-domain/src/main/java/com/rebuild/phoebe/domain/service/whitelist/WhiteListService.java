package com.rebuild.phoebe.domain.service.whitelist;

import com.rebuild.phoebe.domain.entity.WhiteListItem;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.repository.WhiteListItemRepository;
import com.rebuild.phoebe.domain.config.RedisSupportConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 名单服务（含黑名单类型）。
 * <p>
 * 名单读多写少（CPT 下单、计划创建、巡检任务都要查），查询结果走 Spring Cache：
 * 默认内存缓存，redis profile 下为 Redis 缓存（key：phoebe:cache:whitelist::has:类型:值）。
 * 写入后"延迟双删"：立即清一次，事务结束（提交或回滚）后再清一次，
 * 防止事务未提交期间被其他请求读到旧值并回填缓存、或回滚后缓存里留下未提交的新值。
 */
@Service
public class WhiteListService {
    @Autowired
    private WhiteListItemRepository whiteListItemRepository;
    @Autowired
    private CacheManager cacheManager;

    @Cacheable(cacheNames = RedisSupportConfig.CACHE_WHITELIST, key = "'has:' + #type + ':' + #value", condition = "#value != null")
    public boolean isInWhiteList(Object value, WhiteListType type) {
        if (value == null) {
            return false;
        }
        return whiteListItemRepository.existsByTypeAndItemValue(type, String.valueOf(value));
    }

    public List<WhiteListItem> getWhiteList(WhiteListType type) {
        return type == null ? whiteListItemRepository.findAllByOrderByIdAsc()
                : whiteListItemRepository.findByTypeOrderByIdAsc(type);
    }

    @Cacheable(cacheNames = RedisSupportConfig.CACHE_WHITELIST, key = "'values:' + #type")
    public List<String> getWhiteListValues(WhiteListType type) {
        return getWhiteList(type).stream().map(WhiteListItem::getItemValue).collect(Collectors.toList());
    }

    public WhiteListItem add(WhiteListType type, String value, String remark) {
        WhiteListItem item = new WhiteListItem();
        item.setType(type);
        item.setItemValue(value.trim());
        item.setRemark(remark);
        whiteListItemRepository.save(item);
        evictCache();
        return item;
    }

    public void remove(Long id) {
        whiteListItemRepository.deleteById(id);
        evictCache();
    }

    /** 延迟双删：现在清一次；在事务里再登记一次事务结束后清。 */
    private void evictCache() {
        Cache cache = cacheManager.getCache(RedisSupportConfig.CACHE_WHITELIST);
        if (cache == null) {
            return;
        }
        cache.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    cache.clear();
                }
            });
        }
    }
}
