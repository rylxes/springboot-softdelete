package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.RecreateStrategy;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The resolved soft-delete settings of one entity: column, on/off, retention, recreate strategy
 * and unique fields. Built once at startup.
 */
public final class EntityPolicy {

    private final Class<?> type;
    private final String entityName;
    private final String table;
    private final String column;
    private final boolean enabled;
    private final RetentionPeriod retention;
    private final RecreateStrategy strategy;
    private final List<Field> uniqueFields;
    private final Map<Field, Integer> uniqueLengths;
    private final String idAttribute;

    public EntityPolicy(Class<?> type, String entityName, String table, String column, boolean enabled,
                        RetentionPeriod retention, RecreateStrategy strategy, List<Field> uniqueFields,
                        Map<Field, Integer> uniqueLengths, String idAttribute) {
        this.type = type;
        this.entityName = entityName;
        this.table = table;
        this.column = column;
        this.enabled = enabled;
        this.retention = retention;
        this.strategy = strategy;
        this.uniqueFields = Collections.unmodifiableList(uniqueFields);
        this.uniqueLengths = Collections.unmodifiableMap(uniqueLengths);
        this.idAttribute = idAttribute;
    }

    public Class<?> getType() {
        return type;
    }

    /** JPA entity name, used in JPQL. */
    public String getEntityName() {
        return entityName;
    }

    public String getTable() {
        return table;
    }

    /** Physical soft-delete column. */
    public String getColumn() {
        return column;
    }

    /** Whether soft delete is switched on for this table. */
    public boolean isEnabled() {
        return enabled;
    }

    public RetentionPeriod getRetention() {
        return retention;
    }

    public RecreateStrategy getStrategy() {
        return strategy;
    }

    /** Fields marked {@code @SoftDeleteUnique}, accessible. */
    public List<Field> getUniqueFields() {
        return uniqueFields;
    }

    /** Column length of each unique field (255 when not declared). */
    public int lengthOf(Field field) {
        Integer len = uniqueLengths.get(field);
        return len == null ? 255 : len;
    }

    public String getIdAttribute() {
        return idAttribute;
    }

    @Override
    public String toString() {
        return entityName + "(" + table + "." + column + (enabled ? "" : ", off") + ")";
    }
}
