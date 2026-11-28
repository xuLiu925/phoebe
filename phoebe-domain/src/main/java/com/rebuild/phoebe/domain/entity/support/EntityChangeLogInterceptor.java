package com.rebuild.phoebe.domain.entity.support;

import org.hibernate.Interceptor;
import org.hibernate.type.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Hibernate 拦截器：实体插入、更新、删除时把变化的字段写入日志（logger 名 phoebe.entity-change，INFO 级别）。
 * <p>
 * 只记录日志，不写 pb_operation_log：业务操作记录仍由各服务显式调用 OpLogService，
 * 避免同一操作出现两条记录、也避免在 flush 过程中再写库。
 * 日志、统计类高频表（展现、点击、日报、操作记录）不记录。
 */
public class EntityChangeLogInterceptor implements Interceptor {
    private static final Logger LOG = LoggerFactory.getLogger("phoebe.entity-change");
    private static final Set<String> SKIP_ENTITIES = Set.of("ImpressionLog", "ClickLog", "DailyStat", "MpDailyStat",
            "OperationLog", "TaskLog", "Alert", "MailLog");
    private static final Set<String> SKIP_PROPERTIES = Set.of("createdAt", "updatedAt", "version", "creator", "updater");
    private static final int MAX_VALUE_LENGTH = 200;

    @Override
    public boolean onFlushDirty(Object entity, Object id, Object[] currentState, Object[] previousState,
                                String[] propertyNames, Type[] types) {
        if (enabled(entity)) {
            StringJoiner changes = new StringJoiner(", ");
            for (int i = 0; i < propertyNames.length; i++) {
                Object before = previousState == null ? null : previousState[i];
                if (!SKIP_PROPERTIES.contains(propertyNames[i]) && !Objects.equals(before, currentState[i])) {
                    changes.add(propertyNames[i] + ": " + abbreviate(before) + " -> " + abbreviate(currentState[i]));
                }
            }
            if (changes.length() > 0) {
                LOG.info("UPDATE {}#{} by {} {{}}", name(entity), id, EntityAuditListener.currentOperator(), changes);
            }
        }
        return false;
    }

    @Override
    public boolean onSave(Object entity, Object id, Object[] state, String[] propertyNames, Type[] types) {
        if (enabled(entity)) {
            LOG.info("INSERT {} by {}", name(entity), EntityAuditListener.currentOperator());
        }
        return false;
    }

    @Override
    public void onDelete(Object entity, Object id, Object[] state, String[] propertyNames, Type[] types) {
        if (enabled(entity)) {
            LOG.info("DELETE {}#{} by {}", name(entity), id, EntityAuditListener.currentOperator());
        }
    }

    private static boolean enabled(Object entity) {
        return LOG.isInfoEnabled() && !SKIP_ENTITIES.contains(name(entity));
    }

    private static String name(Object entity) {
        return entity.getClass().getSimpleName();
    }

    private static String abbreviate(Object v) {
        String s = String.valueOf(v);
        return s.length() > MAX_VALUE_LENGTH ? s.substring(0, MAX_VALUE_LENGTH) + "…" : s;
    }
}
