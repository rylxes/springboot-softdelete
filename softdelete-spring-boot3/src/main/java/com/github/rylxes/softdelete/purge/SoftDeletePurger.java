package com.github.rylxes.softdelete.purge;

import com.github.rylxes.softdelete.SoftDeletable;
import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import com.github.rylxes.softdelete.event.TrashPurgedEvent;
import com.github.rylxes.softdelete.support.EntityPolicy;
import com.github.rylxes.softdelete.support.RetentionPeriod;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Permanently deletes rows that have been in the trash longer than their retention.
 * <p>
 * Ids are read a page at a time ({@code softdelete.purge.batch-size}); each row is deleted in its own
 * transaction (locked, then re-checked, so a concurrent restore wins), so a row that fails (an unknown foreign key) or must wait (related rows not yet due) is
 * rolled back and counted while the rest of the run continues.
 */
public class SoftDeletePurger {

    private static final Logger log = LoggerFactory.getLogger(SoftDeletePurger.class);

    private final SoftDeleteEngine engine;
    private final EntityManager entityManager;
    private final SoftDeleteProperties properties;
    private final ObjectProvider<SoftDeletePurgeLock> lock;
    private final ApplicationEventPublisher publisher;
    private final TransactionTemplate rowTx;
    private final TransactionTemplate readTx;

    public SoftDeletePurger(SoftDeleteEngine engine, EntityManager entityManager, PlatformTransactionManager tm,
                            SoftDeleteProperties properties, ObjectProvider<SoftDeletePurgeLock> lock,
                            ApplicationEventPublisher publisher) {
        this.engine = engine;
        this.entityManager = entityManager;
        this.properties = properties;
        this.lock = lock;
        this.publisher = publisher;
        this.rowTx = new TransactionTemplate(tm);
        this.rowTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readTx = new TransactionTemplate(tm);
        this.readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readTx.setReadOnly(true);
    }

    /** Purges every soft-deletable entity whose retention is not 'never'. */
    public List<PurgeResult> purgeAll() {
        SoftDeletePurgeLock purgeLock = lock.getIfAvailable();
        if (purgeLock != null && !purgeLock.tryAcquire()) {
            log.info("Soft delete purge skipped: another instance holds the purge lock");
            return new ArrayList<PurgeResult>();
        }
        try {
            List<PurgeResult> results = new ArrayList<PurgeResult>();
            for (EntityPolicy policy : engine.getRegistry().policies()) {
                if (policy.getRetention().isNever() || !managedHere(policy.getType())) {
                    continue;
                }
                results.add(purge(policy.getType(), policy.getRetention()));
            }
            return results;
        } finally {
            if (purgeLock != null) {
                purgeLock.release();
            }
        }
    }

    /** Purges one entity type with its configured retention. */
    public PurgeResult purge(Class<?> type) {
        return purge(type, policy(type).getRetention());
    }

    /** Purges one entity type with the given retention. */
    public PurgeResult purge(final Class<?> type, RetentionPeriod retention) {
        final EntityPolicy policy = policy(type);
        final Instant now = engine.now();
        final boolean dryRun = properties.getPurge().isDryRun();
        if (retention.isNever()) {
            return new PurgeResult(type, null, 0, 0, 0, dryRun);
        }
        final Instant cutoff = retention.cutoff(now, engine.purgeZone());
        final String from = " FROM " + policy.getEntityName() + " e WHERE e." + SoftDeletable.DELETED_AT_ATTRIBUTE
                + " < :cutoff";

        if (dryRun) {
            long eligible = readTx.execute(new TransactionCallback<Long>() {
                @Override
                public Long doInTransaction(TransactionStatus status) {
                    final TypedQuery<Long> q = entityManager.createQuery("SELECT COUNT(e)" + from, Long.class)
                            .setParameter("cutoff", cutoff);
                    return engine.withFilters(entityManager, false, false, new Supplier<Long>() {
                        @Override
                        public Long get() {
                            return q.getSingleResult();
                        }
                    });
                }
            });
            log.info("Soft delete purge (dry run) {}: {} row(s) deleted before {} would be purged",
                    policy.getEntityName(), eligible, cutoff);
            publisher.publishEvent(new TrashPurgedEvent(type, eligible, cutoff, true));
            return new PurgeResult(type, cutoff, eligible, 0, 0, true);
        }

        long purged = 0;
        long postponed = 0;
        long failed = 0;
        Object lastId = null;
        final int batch = Math.max(1, properties.getPurge().getBatchSize());
        final String idAttr = policy.getIdAttribute();
        while (true) {
            final Object after = lastId;
            List<Object> ids = readTx.execute(new TransactionCallback<List<Object>>() {
                @Override
                public List<Object> doInTransaction(TransactionStatus status) {
                    final TypedQuery<Object> q = entityManager.createQuery("SELECT e." + idAttr + from
                            + (after == null ? "" : " AND e." + idAttr + " > :after") + " ORDER BY e." + idAttr, Object.class)
                            .setParameter("cutoff", cutoff).setMaxResults(batch);
                    if (after != null) {
                        q.setParameter("after", after);
                    }
                    return engine.withFilters(entityManager, false, false, new Supplier<List<Object>>() {
                        @Override
                        public List<Object> get() {
                            return q.getResultList();
                        }
                    });
                }
            });
            if (ids.isEmpty()) {
                break;
            }
            for (final Object id : ids) {
                try {
                    Boolean done = rowTx.execute(new TransactionCallback<Boolean>() {
                        @Override
                        public Boolean doInTransaction(TransactionStatus status) {
                            Object row = entityManager.find(type, id, LockModeType.PESSIMISTIC_WRITE);
                            if (!(row instanceof SoftDeletable) || ((SoftDeletable) row).getDeletedAt() == null
                                    || !((SoftDeletable) row).getDeletedAt().isBefore(cutoff)) {
                                return Boolean.FALSE;
                            }
                            engine.purge(entityManager, row, now);
                            entityManager.flush();
                            return Boolean.TRUE;
                        }
                    });
                    if (Boolean.TRUE.equals(done)) {
                        purged++;
                    }
                } catch (SoftDeleteEngine.PurgePostponedException e) {
                    postponed++;
                    log.debug("Soft delete purge postponed: {}", e.getMessage());
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("Soft delete purge of {} {} failed: {}", policy.getEntityName(), id, rootMessage(e));
                }
            }
            lastId = ids.get(ids.size() - 1);
            if (ids.size() < batch) {
                break;
            }
        }
        PurgeResult result = new PurgeResult(type, cutoff, purged, postponed, failed, false);
        if (purged > 0 || postponed > 0 || failed > 0) {
            log.info("Soft delete purge {}", result);
        }
        publisher.publishEvent(new TrashPurgedEvent(type, purged, cutoff, false));
        return result;
    }

    private EntityPolicy policy(Class<?> type) {
        EntityPolicy policy = engine.getRegistry().policyFor(type);
        if (policy == null) {
            throw new IllegalArgumentException(type.getName() + " is not a soft-deletable entity");
        }
        return policy;
    }

    private boolean managedHere(Class<?> type) {
        try {
            entityManager.getMetamodel().entity(type);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t.getMessage();
    }
}
