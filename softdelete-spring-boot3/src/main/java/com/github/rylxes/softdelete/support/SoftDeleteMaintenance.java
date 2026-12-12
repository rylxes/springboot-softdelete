package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.RecreateStrategy;
import com.github.rylxes.softdelete.SoftDeletable;
import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Supplier;

/**
 * One-off maintenance. {@link #tombstoneExistingTrash} frees the unique values of rows that were
 * soft-deleted before tombstones existed (1.x, or before a field got {@code @SoftDeleteUnique}).
 * Nothing here runs by itself.
 */
public class SoftDeleteMaintenance {

    private static final Logger log = LoggerFactory.getLogger(SoftDeleteMaintenance.class);

    private final SoftDeleteEngine engine;
    private final EntityManager entityManager;
    private final SoftDeleteProperties properties;
    private final TransactionTemplate tx;

    public SoftDeleteMaintenance(SoftDeleteEngine engine, EntityManager entityManager, PlatformTransactionManager tm,
                                 SoftDeleteProperties properties) {
        this.engine = engine;
        this.entityManager = entityManager;
        this.properties = properties;
        this.tx = new TransactionTemplate(tm);
    }

    /**
     * Adds tombstones to trashed rows whose unique values are still plain.
     *
     * @return rows changed (or that would change, with {@code dryRun})
     */
    public long tombstoneExistingTrash(final Class<?> type, final boolean dryRun) {
        final EntityPolicy policy = engine.getRegistry().policyFor(type);
        if (policy == null || policy.getStrategy() != RecreateStrategy.FREE_UNIQUE || policy.getUniqueFields().isEmpty()) {
            return 0;
        }
        final String sep = properties.getRecreate().getTombstoneSeparator();
        Long changed = tx.execute(new TransactionCallback<Long>() {
            @Override
            public Long doInTransaction(TransactionStatus status) {
                List<?> trashed = engine.withFilters(entityManager, false, false, new Supplier<List<?>>() {
                    @Override
                    public List<?> get() {
                        return entityManager.createQuery("SELECT e FROM " + policy.getEntityName() + " e WHERE e."
                                + SoftDeletable.DELETED_AT_ATTRIBUTE + " IS NOT NULL").getResultList();
                    }
                });
                long count = 0;
                for (Object row : trashed) {
                    boolean rowChanged = false;
                    for (Field f : policy.getUniqueFields()) {
                        String value = (String) SoftDeleteEngine.read(f, row);
                        if (value == null || Tombstone.isTombstoned(value, sep)) {
                            continue;
                        }
                        String t = Tombstone.apply(value, engine.nextTombstoneInstant(), sep);
                        if (t.length() > policy.lengthOf(f)) {
                            log.warn("Soft delete: {} '{}' of {} is too long to tombstone; left as is",
                                    f.getName(), value, policy.getEntityName());
                            continue;
                        }
                        if (!dryRun) {
                            SoftDeleteEngine.write(f, row, t);
                        }
                        rowChanged = true;
                    }
                    if (rowChanged) {
                        count++;
                    }
                }
                if (dryRun) {
                    status.setRollbackOnly();
                }
                return count;
            }
        });
        log.info("Soft delete: {} trashed {} row(s) {}tombstoned", changed, policy.getEntityName(), dryRun ? "would be " : "");
        return changed == null ? 0 : changed;
    }
}
