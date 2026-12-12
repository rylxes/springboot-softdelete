package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.RecreateStrategy;
import com.github.rylxes.softdelete.RelationAction;
import com.github.rylxes.softdelete.SoftDeletable;
import com.github.rylxes.softdelete.SoftDeletableEntity;
import com.github.rylxes.softdelete.SoftDeleteActorProvider;
import com.github.rylxes.softdelete.SoftDeleteAuditable;
import com.github.rylxes.softdelete.SoftDeleteDisabledException;
import com.github.rylxes.softdelete.SoftDeleteRestoreConflictException;
import com.github.rylxes.softdelete.SoftDeleteRestrictedException;
import com.github.rylxes.softdelete.SoftDeleteTombstoneOverflowException;
import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import com.github.rylxes.softdelete.event.EntityForceDeletedEvent;
import com.github.rylxes.softdelete.event.EntityRestoredEvent;
import com.github.rylxes.softdelete.event.EntityRevivedEvent;
import com.github.rylxes.softdelete.event.EntitySoftDeletedEvent;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.SingularAttribute;
import org.hibernate.Hibernate;
import org.hibernate.Session;
import org.hibernate.engine.spi.SessionImplementor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;

import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Every soft delete, restore, revive and permanent delete goes through here, whether it starts in a
 * repository method, in {@code em.remove}, in a JPA cascade, or in the purge.
 * <p>
 * Timestamps are truncated to whole seconds so that a parent and the children deleted with it
 * compare equal on every database (MySQL {@code DATETIME} keeps no fractions by default); restore
 * relies on that equality.
 */
public class SoftDeleteEngine {

    private static final Logger log = LoggerFactory.getLogger(SoftDeleteEngine.class);

    /** How a permanent delete was started; decides how relations are handled. */
    enum Mode {
        /** {@code em.remove} of a hard entity (plain, or soft delete switched off). */
        PLAIN,
        /** {@code forceDelete*}. */
        FORCE,
        /** The purge. */
        PURGE
    }

    private enum Which { ACTIVE, ALL, TRASHED, TRASHED_AT }

    /** Thrown inside a purge row transaction when the row must wait; rolls the row back. */
    public static final class PurgePostponedException extends RuntimeException {
        PurgePostponedException(String message) {
            super(message, null, false, false);
        }
    }

    private final SoftDeleteRegistry registry;
    private final SoftDeleteProperties properties;
    private final ObjectProvider<SoftDeleteActorProvider> actorProvider;
    private final ApplicationEventPublisher publisher;
    private final ObjectProvider<SoftDeletePurger> purger;
    private volatile Clock clock = Clock.systemUTC();
    private final AtomicLong lastTombstoneMillis = new AtomicLong();

    public SoftDeleteEngine(SoftDeleteRegistry registry, SoftDeleteProperties properties,
                            ObjectProvider<SoftDeleteActorProvider> actorProvider, ApplicationEventPublisher publisher,
                            ObjectProvider<SoftDeletePurger> purger) {
        this.registry = registry;
        this.properties = properties;
        this.actorProvider = actorProvider;
        this.publisher = publisher;
        this.purger = purger;
    }

    public SoftDeleteRegistry getRegistry() {
        return registry;
    }

    public SoftDeletePurger getPurger() {
        return purger.getObject();
    }

    /** For tests: the clock used for {@code deleted_at} and purge cutoffs. */
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }

    /**
     * Time used in tombstone suffixes: milliseconds, strictly increasing within this JVM, so the same value
     * deleted twice in one second (or one millisecond) still gets two different tombstones.
     */
    public Instant nextTombstoneInstant() {
        long now = Instant.now(clock).toEpochMilli();
        while (true) {
            long last = lastTombstoneMillis.get();
            long next = Math.max(now, last + 1);
            if (lastTombstoneMillis.compareAndSet(last, next)) {
                return Instant.ofEpochMilli(next);
            }
        }
    }

    public ZoneId purgeZone() {
        return ZoneId.of(properties.getPurge().getZone());
    }

    // ── Soft delete ─────────────────────────────────────────────

    /** Explicit soft delete ({@code softDelete*}). Refused when the table is switched off. */
    public void softDelete(EntityManager em, Object entity) {
        EntityPolicy policy = requirePolicy(entity);
        if (!policy.isEnabled()) {
            throw new SoftDeleteDisabledException("Soft delete is switched off for " + policy.getEntityName()
                    + " (softdelete.tables." + policy.getTable() + ".enabled=false); use delete() or forceDelete()");
        }
        doSoftDelete(em, entity, now(), new IdentityHashMap<Object, Boolean>());
        em.flush();
    }

    /**
     * A removal intercepted by the delete listener. A top-level removal of an entity with unique fields is
     * flushed at once, so the freed value can be inserted again in the same transaction (Hibernate runs
     * inserts before updates at flush).
     */
    void softDeleteFromListener(EntityManager em, Object entity, boolean topLevel) {
        IdentityHashMap<Object, Boolean> visited = new IdentityHashMap<Object, Boolean>();
        Map<Field, Object> tombstones = doSoftDelete(em, entity, now(), visited);
        boolean anyTombstone = visited.containsKey(TOMBSTONED);
        if (topLevel && anyTombstone) {
            em.flush();
        } else if (!tombstones.isEmpty() && insideFlushOrCascade(em)) {
            // orphan removal runs inside a flush; write the freed values now, before that flush's queued inserts
            writeNow(em, entity, tombstones);
        }
    }

    /** Marker key in the visited map: some entity in this operation got a tombstone. */
    private static final Object TOMBSTONED = new Object();

    /** @return the tombstones written on this entity (empty if none) */
    private Map<Field, Object> doSoftDelete(EntityManager em, Object entity, Instant at, IdentityHashMap<Object, Boolean> visited) {
        Map<Field, Object> none = new LinkedHashMap<Field, Object>();
        if (visited.put(entity, Boolean.TRUE) != null) {
            return none;
        }
        EntityPolicy policy = requirePolicy(entity);
        Object managed = managed(em, entity);
        if (managed == null) {
            return none;
        }
        visited.put(managed, Boolean.TRUE);
        if (((SoftDeletable) managed).isDeleted()) {
            if (managed != entity) {
                ((SoftDeletable) entity).setDeletedAt(((SoftDeletable) managed).getDeletedAt());
            }
            return none;
        }
        Map<Field, Object> tombstones = tombstones(policy, managed);
        if (!tombstones.isEmpty()) {
            visited.put(TOMBSTONED, Boolean.TRUE);
        }

        List<RelationPolicy> relations = registry.relationsOfParent(policy.getType());
        for (RelationPolicy r : relations) {
            if (softAction(r) == RelationAction.RESTRICT) {
                long active = countChildren(em, r, managed, Which.ACTIVE, null);
                if (active > 0) {
                    throw new SoftDeleteRestrictedException("Cannot delete " + policy.getEntityName() + " "
                            + idOf(em, managed) + ": " + active + " active " + r.getChildEntityName()
                            + " row(s) reference it (" + r.describe() + " is RESTRICT)");
                }
            }
        }
        for (RelationPolicy r : relations) {
            RelationAction action = softAction(r);
            if (action == RelationAction.CASCADE && registry.isSoftEnabled(r.getChildType())) {
                for (Object child : children(em, r, managed, Which.ACTIVE, null)) {
                    doSoftDelete(em, child, at, visited);
                }
            } else if (action == RelationAction.DETACH) {
                detach(em, r, managed, Which.ACTIVE);
            }
        }

        String actor = null;
        if (managed instanceof SoftDeleteAuditable) {
            SoftDeleteActorProvider provider = actorProvider.getIfAvailable();
            actor = provider == null ? null : provider.currentActor();
        }
        for (Object target : distinct(entity, managed)) {
            for (Map.Entry<Field, Object> t : tombstones.entrySet()) {
                write(t.getKey(), target, t.getValue());
            }
            ((SoftDeletable) target).setDeletedAt(at);
            if (target instanceof SoftDeleteAuditable) {
                ((SoftDeleteAuditable) target).setDeletedBy(actor);
            }
        }
        publisher.publishEvent(new EntitySoftDeletedEvent(managed, at));
        return tombstones;
    }

    private void writeNow(EntityManager em, Object entity, Map<Field, Object> values) {
        EntityPolicy policy = requirePolicy(entity);
        StringBuilder jpql = new StringBuilder("update " + policy.getEntityName() + " e set ");
        int i = 0;
        for (Field f : values.keySet()) {
            jpql.append(i == 0 ? "" : ", ").append("e.").append(f.getName()).append(" = :v").append(i++);
        }
        jpql.append(" where e.").append(policy.getIdAttribute()).append(" = :id");
        Query q = em.createQuery(jpql.toString());
        q.setFlushMode(FlushModeType.COMMIT);
        i = 0;
        for (Object v : values.values()) {
            q.setParameter("v" + i++, v);
        }
        q.setParameter("id", idOf(em, entity));
        q.executeUpdate();
    }

    /** Hibernate is flushing or cascading; flushing now would fail ("Flush during cascade is dangerous"). */
    static boolean insideFlushOrCascade(EntityManager em) {
        org.hibernate.engine.spi.PersistenceContext pc = em.unwrap(SessionImplementor.class).getPersistenceContext();
        return pc.isFlushing() || pc.getCascadeLevel() > 0;
    }

    /** What a soft delete of the parent does for this relation. SAFE becomes CASCADE or NONE. */
    private RelationAction softAction(RelationPolicy r) {
        if (r.getAction() == RelationAction.SAFE) {
            return registry.isSoftEnabled(r.getChildType()) ? RelationAction.CASCADE : RelationAction.NONE;
        }
        return r.getAction();
    }

    private Map<Field, Object> tombstones(EntityPolicy policy, Object entity) {
        Map<Field, Object> result = new LinkedHashMap<Field, Object>();
        if (policy.getStrategy() != RecreateStrategy.FREE_UNIQUE || policy.getUniqueFields().isEmpty()) {
            return result;
        }
        Instant at = nextTombstoneInstant();
        String sep = properties.getRecreate().getTombstoneSeparator();
        for (Field f : policy.getUniqueFields()) {
            String value = (String) read(f, entity);
            if (value == null || Tombstone.isTombstoned(value, sep)) {
                continue;
            }
            String tombstoned = Tombstone.apply(value, at, sep);
            if (tombstoned.length() > policy.lengthOf(f)) {
                throw new SoftDeleteTombstoneOverflowException("Cannot soft-delete " + policy.getEntityName() + ": "
                        + f.getName() + " '" + value + "' plus the tombstone suffix needs " + tombstoned.length()
                        + " characters but the column holds " + policy.lengthOf(f)
                        + ". Widen the column or use the REVIVE strategy. Nothing was changed.");
            }
            result.put(f, tombstoned);
        }
        return result;
    }

    // ── Restore ─────────────────────────────────────────────────

    public void restore(EntityManager em, Object entity) {
        requirePolicy(entity);
        Object managed = managed(em, entity);
        if (managed == null) {
            return;
        }
        doRestore(em, managed, new IdentityHashMap<Object, Boolean>());
        if (managed != entity) {
            copyRestoredState(managed, entity);
        }
        em.flush();
    }

    private void doRestore(EntityManager em, Object entity, IdentityHashMap<Object, Boolean> visited) {
        if (visited.put(entity, Boolean.TRUE) != null) {
            return;
        }
        EntityPolicy policy = requirePolicy(entity);
        SoftDeletable sd = (SoftDeletable) entity;
        if (!sd.isDeleted()) {
            return;
        }
        Instant at = sd.getDeletedAt();
        String sep = properties.getRecreate().getTombstoneSeparator();
        Map<Field, Object> values = new LinkedHashMap<Field, Object>();
        for (Field f : policy.getUniqueFields()) {
            Object v = read(f, entity);
            values.put(f, v instanceof String ? Tombstone.strip((String) v, sep) : v);
        }
        checkConflict(em, policy, entity, values);

        for (Map.Entry<Field, Object> v : values.entrySet()) {
            write(v.getKey(), entity, v.getValue());
        }
        sd.setDeletedAt(null);
        if (entity instanceof SoftDeleteAuditable) {
            ((SoftDeleteAuditable) entity).setDeletedBy(null);
        }
        for (RelationPolicy r : registry.relationsOfParent(policy.getType())) {
            if (registry.policyFor(r.getChildType()) == null) {
                continue;
            }
            RelationAction action = r.getAction();
            if (action == RelationAction.SAFE || action == RelationAction.CASCADE) {
                for (Object child : children(em, r, entity, Which.TRASHED_AT, at)) {
                    doRestore(em, child, visited);
                }
            }
        }
        publisher.publishEvent(new EntityRestoredEvent(entity, now()));
    }

    private void checkConflict(EntityManager em, EntityPolicy policy, Object entity, Map<Field, Object> values) {
        if (values.isEmpty() || values.containsValue(null)) {
            return;
        }
        StringBuilder jpql = new StringBuilder("select count(e) from " + policy.getEntityName() + " e where ");
        int i = 0;
        for (Field f : values.keySet()) {
            jpql.append(i == 0 ? "" : " and ").append("e.").append(f.getName()).append(" = :v").append(i++);
        }
        final TypedQuery<Long> q = query(em, jpql.toString(), Long.class);
        i = 0;
        for (Object v : values.values()) {
            q.setParameter("v" + i++, v);
        }
        long clashes = withFilters(em, true, false, new Supplier<Long>() {
            @Override
            public Long get() {
                return q.getSingleResult();
            }
        });
        if (clashes > 0) {
            throw new SoftDeleteRestoreConflictException("Cannot restore " + policy.getEntityName() + " "
                    + idOf(em, entity) + ": an active row already has " + describe(values)
                    + ". Delete or change that row first.");
        }
    }

    // ── Revive (REVIVE strategy) ────────────────────────────────

    /**
     * For a new entity under REVIVE: finds the most recently trashed row with the same unique values,
     * copies the new entity's non-null state onto it and clears {@code deleted_at}.
     *
     * @return the revived managed entity, or {@code null} to insert normally
     */
    public <T> T reviveIfTrashed(EntityManager em, T entity) {
        final EntityPolicy policy = registry.policyFor(Hibernate.getClass(entity));
        if (policy == null || policy.getStrategy() != RecreateStrategy.REVIVE || policy.getUniqueFields().isEmpty()) {
            return null;
        }
        String sep = properties.getRecreate().getTombstoneSeparator();
        StringBuilder jpql = new StringBuilder("select e from " + policy.getEntityName()
                + " e where e." + SoftDeletable.DELETED_AT_ATTRIBUTE + " is not null");
        Map<String, Object> params = new LinkedHashMap<String, Object>();
        int i = 0;
        for (Field f : policy.getUniqueFields()) {
            Object v = read(f, entity);
            if (v == null) {
                return null;
            }
            if (v instanceof String) {
                jpql.append(" and (e.").append(f.getName()).append(" = :v").append(i)
                        .append(" or e.").append(f.getName()).append(" like :l").append(i).append(" escape '!')");
                params.put("l" + i, escapeLike((String) v) + escapeLike(sep) + "%");
            } else {
                jpql.append(" and e.").append(f.getName()).append(" = :v").append(i);
            }
            params.put("v" + i, v);
            i++;
        }
        jpql.append(" order by e.").append(SoftDeletable.DELETED_AT_ATTRIBUTE).append(" desc");
        @SuppressWarnings("unchecked")
        final TypedQuery<T> q = query(em, jpql.toString(), (Class<T>) policy.getType());
        for (Map.Entry<String, Object> p : params.entrySet()) {
            q.setParameter(p.getKey(), p.getValue());
        }
        q.setMaxResults(1);
        List<T> found = withFilters(em, false, false, new Supplier<List<T>>() {
            @Override
            public List<T> get() {
                return q.getResultList();
            }
        });
        if (found.isEmpty()) {
            return null;
        }
        T revived = found.get(0);
        copyState(em, entity, revived, policy.getType());
        ((SoftDeletable) revived).setDeletedAt(null);
        if (revived instanceof SoftDeleteAuditable) {
            ((SoftDeleteAuditable) revived).setDeletedBy(null);
        }
        publisher.publishEvent(new EntityRevivedEvent(revived, now()));
        return revived;
    }

    // ── Permanent delete ────────────────────────────────────────

    public void forceDelete(EntityManager em, Object entity) {
        Object managed = managed(em, entity);
        if (managed == null) {
            return;
        }
        hardDelete(em, managed, Mode.FORCE, now(), new IdentityHashMap<Object, Boolean>(), null);
        em.flush();
    }

    /** {@code em.remove} of an entity that is not soft-deleted (plain entity or switched-off table). */
    void hardDeleteFromListener(EntityManager em, Object entity, Runnable remover) {
        hardDelete(em, entity, Mode.PLAIN, now(), new IdentityHashMap<Object, Boolean>(), remover);
    }

    /**
     * Purges one trashed row and what must go with it.
     *
     * @throws PurgePostponedException when related rows must stay; the caller rolls back the row
     */
    public void purge(EntityManager em, Object entity, Instant now) {
        Object managed = managed(em, entity);
        if (managed != null) {
            hardDelete(em, managed, Mode.PURGE, now, new IdentityHashMap<Object, Boolean>(), null);
        }
    }

    private void hardDelete(final EntityManager em, final Object entity, Mode mode, Instant now,
                            IdentityHashMap<Object, Boolean> visited, Runnable remover) {
        if (visited.put(entity, Boolean.TRUE) != null) {
            return;
        }
        Class<?> type = Hibernate.getClass(entity);
        String blocked = null;
        final List<Object> toDelete = new ArrayList<Object>();
        final List<RelationPolicy> toDetach = new ArrayList<RelationPolicy>();

        for (RelationPolicy r : registry.relationsOfParent(type)) {
            EntityPolicy child = registry.policyFor(r.getChildType());
            boolean childSoft = child != null;
            switch (r.getAction()) {
                case NONE:
                    break;
                case DETACH:
                    toDetach.add(r);
                    break;
                case CASCADE:
                    if (childSoft && mode == Mode.PURGE) {
                        blocked = firstNonNull(blocked, activeBlock(em, r, entity));
                        blocked = firstNonNull(blocked, collectTrashed(em, r, entity, child, mode, now, toDelete));
                    } else {
                        toDelete.addAll(children(em, r, entity, Which.ALL, null));
                    }
                    break;
                case RESTRICT:
                    blocked = firstNonNull(blocked, activeBlock(em, r, entity));
                    if (childSoft) {
                        blocked = firstNonNull(blocked, collectTrashed(em, r, entity, child, mode, now, toDelete));
                    }
                    break;
                default: // SAFE
                    if (mode != Mode.PLAIN) {
                        blocked = firstNonNull(blocked, activeBlock(em, r, entity));
                    }
                    if (childSoft) {
                        blocked = firstNonNull(blocked, collectTrashed(em, r, entity, child, mode, now, toDelete));
                    }
                    break;
            }
        }
        if (blocked != null) {
            String message = "Cannot permanently delete " + type.getSimpleName() + " " + idOf(em, entity) + ": " + blocked;
            if (mode == Mode.PURGE) {
                throw new PurgePostponedException(message);
            }
            throw new SoftDeleteRestrictedException(message);
        }
        for (RelationPolicy r : toDetach) {
            detach(em, r, entity, Which.ALL);
        }
        for (Object child : toDelete) {
            hardDelete(em, child, mode, now, visited, null);
        }
        if (remover != null) {
            HardDeleteScope.run(remover);
        } else {
            HardDeleteScope.run(new Runnable() {
                @Override
                public void run() {
                    Object managed = managed(em, entity);
                    if (managed != null) {
                        em.remove(managed);
                    }
                }
            });
        }
        if (mode != Mode.PURGE && registry.policyFor(type) != null) {
            publisher.publishEvent(new EntityForceDeletedEvent(entity, now));
        }
    }

    private String activeBlock(EntityManager em, RelationPolicy r, Object parent) {
        long active = countChildren(em, r, parent, Which.ACTIVE, null);
        return active > 0 ? active + " active " + r.getChildEntityName() + " row(s) reference it (" + r + ")" : null;
    }

    private String collectTrashed(EntityManager em, RelationPolicy r, Object parent, EntityPolicy child, Mode mode,
                                  Instant now, List<Object> toDelete) {
        List<Object> trashed = children(em, r, parent, Which.TRASHED, null);
        if (mode == Mode.PURGE) {
            for (Object t : trashed) {
                if (!eligible(child, (SoftDeletable) t, now)) {
                    return "trashed " + r.getChildEntityName() + " row(s) are not yet due for purge (retention "
                            + child.getRetention() + ")";
                }
            }
        }
        toDelete.addAll(trashed);
        return null;
    }

    boolean eligible(EntityPolicy policy, SoftDeletable row, Instant now) {
        if (policy.getRetention().isNever() || row.getDeletedAt() == null) {
            return false;
        }
        return row.getDeletedAt().isBefore(policy.getRetention().cutoff(now, purgeZone()));
    }

    // ── Children ────────────────────────────────────────────────

    private List<Object> children(EntityManager em, RelationPolicy r, Object parent, Which which, Instant at) {
        final TypedQuery<Object> q = query(em, childQuery(r, false, which), Object.class);
        q.setParameter("p", parent);
        if (which == Which.TRASHED_AT) {
            q.setParameter("at", at);
        }
        return withFilters(em, which == Which.ACTIVE, false, new Supplier<List<Object>>() {
            @Override
            public List<Object> get() {
                return q.getResultList();
            }
        });
    }

    private long countChildren(EntityManager em, RelationPolicy r, Object parent, Which which, Instant at) {
        final TypedQuery<Long> q = query(em, childQuery(r, true, which), Long.class);
        q.setParameter("p", parent);
        if (which == Which.TRASHED_AT) {
            q.setParameter("at", at);
        }
        return withFilters(em, which == Which.ACTIVE, false, new Supplier<Long>() {
            @Override
            public Long get() {
                return q.getSingleResult();
            }
        });
    }

    private static String childQuery(RelationPolicy r, boolean count, Which which) {
        String select = count ? "select count(c)" : "select c";
        String jpql;
        if (r.getChildAttribute() != null) {
            jpql = select + " from " + r.getChildEntityName() + " c where c." + r.getChildAttribute() + " = :p";
        } else {
            jpql = select + " from " + r.getParentEntityName() + " p join p." + r.getParentAttribute() + " c where p = :p";
        }
        if (which == Which.TRASHED) {
            jpql += " and c." + SoftDeletable.DELETED_AT_ATTRIBUTE + " is not null";
        } else if (which == Which.TRASHED_AT) {
            jpql += " and c." + SoftDeletable.DELETED_AT_ATTRIBUTE + " = :at";
        }
        return jpql;
    }

    private void detach(EntityManager em, RelationPolicy r, Object parent, Which which) {
        if (r.getChildField() != null) {
            for (Object child : children(em, r, parent, which, null)) {
                write(r.getChildField(), child, null);
            }
        } else if (r.getChildAttribute() != null) {
            Query q = em.createQuery("update " + r.getChildEntityName() + " c set c." + r.getChildAttribute()
                    + " = null where c." + r.getChildAttribute() + " = :p");
            q.setParameter("p", parent);
            q.executeUpdate();
        } else if (r.getParentField() != null) {
            Object collection = read(r.getParentField(), parent);
            if (collection instanceof Collection) {
                ((Collection<?>) collection).clear();
            }
        } else {
            log.warn("Soft delete: cannot DETACH {}: no accessible field", r.describe());
        }
    }

    // ── Filters ─────────────────────────────────────────────────

    /**
     * Runs {@code action} with the soft-delete filters set as given on the current session, then puts
     * them back as they were.
     */
    public <T> T withFilters(EntityManager em, boolean hideTrashed, boolean onlyTrashed, Supplier<T> action) {
        return withSessionFilters(em, hideTrashed, onlyTrashed, action);
    }

    private static <T> T withSessionFilters(EntityManager em, boolean hideTrashed, boolean onlyTrashed, Supplier<T> action) {
        Session session = em.unwrap(Session.class);
        if (!session.getSessionFactory().getDefinedFilterNames().contains(SoftDeletableEntity.FILTER_NAME)) {
            return action.get();
        }
        boolean prevHide = session.getEnabledFilter(SoftDeletableEntity.FILTER_NAME) != null;
        boolean prevOnly = session.getEnabledFilter(SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME) != null;
        setFilter(session, SoftDeletableEntity.FILTER_NAME, hideTrashed);
        setFilter(session, SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME, onlyTrashed);
        try {
            return action.get();
        } finally {
            setFilter(session, SoftDeletableEntity.FILTER_NAME, prevHide);
            setFilter(session, SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME, prevOnly);
        }
    }

    /** Whether the row is visible under the session's current filters (for lookups that bypass filters). */
    public static boolean visibleInScope(EntityManager em, Object entity) {
        Session session = em.unwrap(Session.class);
        boolean deleted = entity instanceof SoftDeletable && ((SoftDeletable) entity).isDeleted();
        if (deleted && session.getEnabledFilter(SoftDeletableEntity.FILTER_NAME) != null) {
            return false;
        }
        return deleted || !(entity instanceof SoftDeletable)
                || session.getEnabledFilter(SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME) == null;
    }

    /** Sets the filters of a new EntityManager for the thread's {@link FilterScope} (normally: hide trashed rows). */
    public static void applyScope(EntityManager em) {
        Session session = em.unwrap(Session.class);
        if (session.getSessionFactory().getDefinedFilterNames().contains(SoftDeletableEntity.FILTER_NAME)) {
            FilterScope.Mode mode = FilterScope.current();
            setFilter(session, SoftDeletableEntity.FILTER_NAME, mode == FilterScope.Mode.DEFAULT);
            setFilter(session, SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME, mode == FilterScope.Mode.ONLY_TRASHED);
        }
    }

    /** Runs the action with an existing EntityManager's filters set for the scope, then restores them. */
    public static <T> T withScope(EntityManager em, FilterScope.Mode mode, Supplier<T> action) {
        return withSessionFilters(em, mode == FilterScope.Mode.DEFAULT, mode == FilterScope.Mode.ONLY_TRASHED, action);
    }

    private static void setFilter(Session session, String name, boolean on) {
        boolean enabled = session.getEnabledFilter(name) != null;
        if (on && !enabled) {
            session.enableFilter(name);
        } else if (!on && enabled) {
            session.disableFilter(name);
        }
    }

    // ── Helpers ─────────────────────────────────────────────────

    /**
     * Internal queries do not auto-flush while Hibernate is flushing or cascading (orphan removal runs
     * inside a flush and a nested flush would fail).
     */
    private static <T> TypedQuery<T> query(EntityManager em, String jpql, Class<T> type) {
        TypedQuery<T> q = em.createQuery(jpql, type);
        if (insideFlushOrCascade(em)) {
            q.setFlushMode(FlushModeType.COMMIT);
        }
        return q;
    }

    private EntityPolicy requirePolicy(Object entity) {
        EntityPolicy policy = registry.policyFor(Hibernate.getClass(entity));
        if (policy == null) {
            throw new IllegalArgumentException(Hibernate.getClass(entity).getName()
                    + " is not a soft-deletable entity (extend SoftDeletableEntity)");
        }
        return policy;
    }

    /**
     * The persistence context's instance of this row, loaded fresh when the caller holds a detached copy
     * (a stale copy is never merged over the current state); {@code null} for a transient entity or a
     * row that no longer exists.
     */
    private static Object managed(EntityManager em, Object entity) {
        if (em.contains(entity)) {
            return entity;
        }
        Object id = em.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(entity);
        return id == null ? null : em.find(Hibernate.getClass(entity), id);
    }

    private static List<Object> distinct(Object a, Object b) {
        List<Object> list = new ArrayList<Object>();
        list.add(a);
        if (a != b) {
            list.add(b);
        }
        return list;
    }

    private void copyRestoredState(Object from, Object to) {
        EntityPolicy policy = requirePolicy(from);
        for (Field f : policy.getUniqueFields()) {
            write(f, to, read(f, from));
        }
        ((SoftDeletable) to).setDeletedAt(((SoftDeletable) from).getDeletedAt());
        if (to instanceof SoftDeleteAuditable) {
            ((SoftDeleteAuditable) to).setDeletedBy(((SoftDeleteAuditable) from).getDeletedBy());
        }
    }

    /** Copies non-null basic, embedded and to-one attributes, except id, version and the soft-delete fields. */
    private static void copyState(EntityManager em, Object from, Object to, Class<?> type) {
        EntityType<?> entityType = em.getMetamodel().entity(type);
        for (SingularAttribute<?, ?> a : entityType.getSingularAttributes()) {
            if (a.isId() || a.isVersion()) {
                continue;
            }
            String name = a.getName();
            if (SoftDeletable.DELETED_AT_ATTRIBUTE.equals(name) || "deletedBy".equals(name)) {
                continue;
            }
            Attribute.PersistentAttributeType kind = a.getPersistentAttributeType();
            if (kind != Attribute.PersistentAttributeType.BASIC && kind != Attribute.PersistentAttributeType.EMBEDDED
                    && kind != Attribute.PersistentAttributeType.MANY_TO_ONE
                    && kind != Attribute.PersistentAttributeType.ONE_TO_ONE) {
                continue;
            }
            Member member = a.getJavaMember();
            Object value = readMember(member, from);
            if (value != null) {
                writeMember(member, to, value);
            }
        }
    }

    private static Object readMember(Member member, Object target) {
        try {
            if (member instanceof Field) {
                ((Field) member).setAccessible(true);
                return ((Field) member).get(target);
            }
            Method getter = (Method) member;
            getter.setAccessible(true);
            return getter.invoke(target);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read " + member.getName(), e);
        }
    }

    private static void writeMember(Member member, Object target, Object value) {
        try {
            if (member instanceof Field) {
                ((Field) member).setAccessible(true);
                ((Field) member).set(target, value);
                return;
            }
            Method getter = (Method) member;
            String prop = getter.getName().startsWith("is") ? getter.getName().substring(2) : getter.getName().substring(3);
            Method setter = getter.getDeclaringClass().getDeclaredMethod("set" + prop, getter.getReturnType());
            setter.setAccessible(true);
            setter.invoke(target, value);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot write " + member.getName(), e);
        }
    }

    static Object read(Field f, Object target) {
        try {
            return f.get(Hibernate.unproxy(target));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read " + f.getName(), e);
        }
    }

    static void write(Field f, Object target, Object value) {
        try {
            f.set(Hibernate.unproxy(target), value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot write " + f.getName(), e);
        }
    }

    private static Object idOf(EntityManager em, Object entity) {
        try {
            return em.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(entity);
        } catch (RuntimeException e) {
            return "?";
        }
    }

    private static String describe(Map<Field, Object> values) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Field, Object> v : values.entrySet()) {
            sb.append(sb.length() == 0 ? "" : ", ").append(v.getKey().getName()).append(" = '").append(v.getValue()).append("'");
        }
        return sb.toString();
    }

    private static String escapeLike(String s) {
        return s.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }
}
