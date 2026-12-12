package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.SoftDeletable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolved soft-delete policies for every entity and relation, filled by the Hibernate integrator
 * when each persistence unit starts.
 */
public class SoftDeleteRegistry {

    private final Map<Class<?>, EntityPolicy> policies = new LinkedHashMap<Class<?>, EntityPolicy>();
    private final List<RelationPolicy> relations = new ArrayList<RelationPolicy>();
    private final Map<Class<?>, EntityPolicy> lookupCache = new ConcurrentHashMap<Class<?>, EntityPolicy>();
    private final Map<Class<?>, List<RelationPolicy>> parentCache = new ConcurrentHashMap<Class<?>, List<RelationPolicy>>();
    private static final EntityPolicy NONE = new EntityPolicy(Object.class, "", "", "", false, null, null,
            Collections.<java.lang.reflect.Field>emptyList(), Collections.<java.lang.reflect.Field, Integer>emptyMap(), "id");

    public synchronized void register(EntityPolicy policy) {
        policies.put(policy.getType(), policy);
        lookupCache.clear();
    }

    /**
     * Registers a relation. The same foreign key mapped from both sides without {@code mappedBy} (an owner
     * collection with {@code @JoinColumn} plus a read-only {@code @ManyToOne}) is merged into one relation;
     * a declared action wins over the default.
     */
    public synchronized void register(RelationPolicy relation) {
        for (int i = 0; i < relations.size(); i++) {
            RelationPolicy existing = relations.get(i);
            if (sameForeignKey(existing, relation)) {
                relations.set(i, merge(existing, relation));
                parentCache.clear();
                return;
            }
        }
        relations.add(relation);
        parentCache.clear();
    }

    private static boolean sameForeignKey(RelationPolicy a, RelationPolicy b) {
        return a.getFkColumn() != null && a.getParentType() == b.getParentType() && a.getChildType() == b.getChildType()
                && a.getFkColumn().equalsIgnoreCase(b.getFkColumn() == null ? "" : b.getFkColumn())
                && a.getChildTable().equalsIgnoreCase(b.getChildTable());
    }

    private static RelationPolicy merge(RelationPolicy a, RelationPolicy b) {
        RelationPolicy decider = !a.isDeclared() && b.isDeclared() ? b : a;
        return new RelationPolicy(a.getParentType(), a.getParentEntityName(), a.getChildType(), a.getChildEntityName(),
                a.getChildAttribute() != null ? a.getChildAttribute() : b.getChildAttribute(),
                a.getParentAttribute() != null ? a.getParentAttribute() : b.getParentAttribute(),
                a.getChildField() != null ? a.getChildField() : b.getChildField(),
                a.getParentField() != null ? a.getParentField() : b.getParentField(),
                decider.getAction(), a.isDeclared() || b.isDeclared(), a.getChildTable(), a.getFkColumn(),
                a.getParentTable(), a.getParentPkColumn());
    }

    /** Policy of a soft-deletable entity class (or a subclass / proxy of one), or {@code null}. */
    public EntityPolicy policyFor(Class<?> type) {
        if (type == null || !SoftDeletable.class.isAssignableFrom(type)) {
            return null;
        }
        EntityPolicy cached = lookupCache.get(type);
        if (cached == null) {
            cached = NONE;
            synchronized (this) {
                for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                    EntityPolicy p = policies.get(c);
                    if (p != null) {
                        cached = p;
                        break;
                    }
                }
            }
            lookupCache.put(type, cached);
        }
        return cached == NONE ? null : cached;
    }

    /** Relations in which {@code parentType} (or a supertype) is the parent. */
    public List<RelationPolicy> relationsOfParent(Class<?> parentType) {
        List<RelationPolicy> cached = parentCache.get(parentType);
        if (cached == null) {
            List<RelationPolicy> found = new ArrayList<RelationPolicy>();
            synchronized (this) {
                for (RelationPolicy r : relations) {
                    if (r.getParentType().isAssignableFrom(parentType)) {
                        found.add(r);
                    }
                }
            }
            cached = Collections.unmodifiableList(found);
            parentCache.put(parentType, cached);
        }
        return cached;
    }

    public synchronized Collection<EntityPolicy> policies() {
        return Collections.unmodifiableList(new ArrayList<EntityPolicy>(policies.values()));
    }

    public synchronized List<RelationPolicy> relations() {
        return Collections.unmodifiableList(new ArrayList<RelationPolicy>(relations));
    }

    /** Whether the type is soft-deletable and switched on. */
    public boolean isSoftEnabled(Class<?> type) {
        EntityPolicy p = policyFor(type);
        return p != null && p.isEnabled();
    }
}
