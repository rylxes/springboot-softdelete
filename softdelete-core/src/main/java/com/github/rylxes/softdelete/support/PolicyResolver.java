package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.OnSoftDelete;
import com.github.rylxes.softdelete.RecreateStrategy;
import com.github.rylxes.softdelete.RelationAction;
import com.github.rylxes.softdelete.SoftDeleteColumn;
import com.github.rylxes.softdelete.SoftDeleteConfigurationException;
import com.github.rylxes.softdelete.SoftDeleteRecreate;
import com.github.rylxes.softdelete.SoftDeleteRetention;
import com.github.rylxes.softdelete.SoftDeleteUnique;
import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import com.github.rylxes.softdelete.config.SoftDeleteProperties.TableSettings;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns annotations and {@code softdelete.*} properties into {@link EntityPolicy} and relation
 * actions. Precedence everywhere: {@code softdelete.tables.<table>} property, then annotation,
 * then global default.
 */
public class PolicyResolver {

    /** Reads a field's declared column length; JPA annotations live in the Boot modules. */
    public interface ColumnLengths {
        int lengthOf(Field field);
    }

    private final SoftDeleteProperties properties;

    public PolicyResolver(SoftDeleteProperties properties) {
        this.properties = properties;
    }

    public String resolveColumn(Class<?> type) {
        SoftDeleteColumn ann = findAnnotation(type, SoftDeleteColumn.class);
        if (ann != null && !ann.value().trim().isEmpty()) {
            return ann.value().trim();
        }
        String global = properties.getColumnName();
        return global == null || global.trim().isEmpty() ? "deleted_at" : global.trim();
    }

    public EntityPolicy resolve(Class<?> type, String entityName, String table, String idAttribute,
                                ColumnLengths lengths) {
        TableSettings settings = tableSettings(table, entityName);

        boolean enabled = properties.isDefaultEnabled();
        if (settings != null && settings.getEnabled() != null) {
            enabled = settings.getEnabled();
        }

        String retentionText = properties.getPurge().getRetention();
        SoftDeleteRetention retAnn = findAnnotation(type, SoftDeleteRetention.class);
        if (retAnn != null) {
            retentionText = retAnn.value();
        }
        if (settings != null && settings.getRetention() != null) {
            retentionText = settings.getRetention();
        }
        RetentionPeriod retention;
        try {
            retention = RetentionPeriod.parse(retentionText);
        } catch (IllegalArgumentException e) {
            throw new SoftDeleteConfigurationException("Entity " + entityName + ": " + e.getMessage());
        }

        RecreateStrategy strategy = properties.getRecreate().getStrategy();
        SoftDeleteRecreate recAnn = findAnnotation(type, SoftDeleteRecreate.class);
        if (recAnn != null) {
            strategy = recAnn.value();
        }
        if (settings != null && settings.getRecreateStrategy() != null) {
            strategy = settings.getRecreateStrategy();
        }

        List<Field> unique = new ArrayList<Field>();
        Map<Field, Integer> uniqueLengths = new LinkedHashMap<Field, Integer>();
        for (Field f : allFields(type)) {
            if (f.isAnnotationPresent(SoftDeleteUnique.class)) {
                if (strategy == RecreateStrategy.FREE_UNIQUE && f.getType() != String.class) {
                    throw new SoftDeleteConfigurationException("Entity " + entityName + ": @SoftDeleteUnique field '"
                            + f.getName() + "' is " + f.getType().getSimpleName()
                            + "; FREE_UNIQUE can only free String values. Use @SoftDeleteRecreate(RecreateStrategy.REVIVE)"
                            + " or a partial unique index for this entity.");
                }
                f.setAccessible(true);
                unique.add(f);
                uniqueLengths.put(f, lengths.lengthOf(f));
            }
        }
        return new EntityPolicy(type, entityName, table, resolveColumn(type), enabled, retention, strategy,
                unique, uniqueLengths, idAttribute);
    }

    /**
     * Resolves the action of a relation.
     *
     * @return the action (never DEFAULT) and whether it was declared
     */
    public Resolved resolveAction(Field childField, Field parentField, String childEntity, String parentEntity) {
        return resolveAction(childField == null ? null : childField.getName(), childField,
                parentField == null ? null : parentField.getName(), parentField, childEntity, parentEntity);
    }

    public Resolved resolveAction(String childAttribute, Field childField, String parentAttribute, Field parentField,
                                  String childEntity, String parentEntity) {
        Map<String, Map<String, RelationAction>> actions = properties.getRelations().getActions();
        RelationAction fromProps = null;
        if (childAttribute != null) {
            fromProps = lookup(actions, childEntity, childAttribute);
        }
        if (fromProps == null && parentAttribute != null) {
            fromProps = lookup(actions, parentEntity, parentAttribute);
        }
        if (fromProps != null && fromProps != RelationAction.DEFAULT) {
            return new Resolved(fromProps, true);
        }
        RelationAction fromAnn = null;
        if (childField != null && childField.isAnnotationPresent(OnSoftDelete.class)) {
            fromAnn = childField.getAnnotation(OnSoftDelete.class).value();
        }
        if ((fromAnn == null || fromAnn == RelationAction.DEFAULT) && parentField != null
                && parentField.isAnnotationPresent(OnSoftDelete.class)) {
            fromAnn = parentField.getAnnotation(OnSoftDelete.class).value();
        }
        if (fromAnn != null && fromAnn != RelationAction.DEFAULT) {
            return new Resolved(fromAnn, true);
        }
        RelationAction def = properties.getRelations().getDefaultAction();
        return new Resolved(def == null || def == RelationAction.DEFAULT ? RelationAction.SAFE : def, false);
    }

    /** {@code softdelete.tables} keys that match no known table or entity. */
    public List<String> unknownTableKeys(Collection<String> knownTablesAndEntities) {
        List<String> known = new ArrayList<String>();
        for (String k : knownTablesAndEntities) {
            known.add(TableKeys.normalize(k));
        }
        List<String> unknown = new ArrayList<String>();
        for (String key : properties.getTables().keySet()) {
            if (!known.contains(TableKeys.normalize(key))) {
                unknown.add(key);
            }
        }
        return unknown;
    }

    /** Explicit {@code tables.<key>.enabled=true} for an entity without soft-delete support. */
    public boolean isExplicitlyEnabled(String table, String entityName) {
        TableSettings s = tableSettings(table, entityName);
        return s != null && Boolean.TRUE.equals(s.getEnabled());
    }

    private TableSettings tableSettings(String table, String entityName) {
        String t = TableKeys.normalize(table);
        String e = TableKeys.normalize(entityName);
        for (Map.Entry<String, TableSettings> entry : properties.getTables().entrySet()) {
            String k = TableKeys.normalize(entry.getKey());
            if (k.equals(t) || k.equals(e)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static RelationAction lookup(Map<String, Map<String, RelationAction>> actions, String entity, String field) {
        for (Map.Entry<String, Map<String, RelationAction>> e : actions.entrySet()) {
            if (TableKeys.normalize(e.getKey()).equals(TableKeys.normalize(entity))) {
                for (Map.Entry<String, RelationAction> f : e.getValue().entrySet()) {
                    if (TableKeys.normalize(f.getKey()).equals(TableKeys.normalize(field))) {
                        return f.getValue();
                    }
                }
            }
        }
        return null;
    }

    public static <A extends java.lang.annotation.Annotation> A findAnnotation(Class<?> type, Class<A> annotation) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            A a = c.getAnnotation(annotation);
            if (a != null) {
                return a;
            }
        }
        return null;
    }

    /** Declared fields of the class and its superclasses, subclass first. */
    public static List<Field> allFields(Class<?> type) {
        List<Field> fields = new ArrayList<Field>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!f.isSynthetic() && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    fields.add(f);
                }
            }
        }
        return fields;
    }

    public static final class Resolved {
        private final RelationAction action;
        private final boolean declared;

        Resolved(RelationAction action, boolean declared) {
            this.action = action;
            this.declared = declared;
        }

        public RelationAction getAction() {
            return action;
        }

        public boolean isDeclared() {
            return declared;
        }
    }
}
