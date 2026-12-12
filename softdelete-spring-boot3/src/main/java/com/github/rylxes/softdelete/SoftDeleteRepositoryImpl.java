package com.github.rylxes.softdelete;

import com.github.rylxes.softdelete.support.RetentionPeriod;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import com.github.rylxes.softdelete.support.SoftDeleteRuntime;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Base class of every repository extending {@link SoftDeleteRepository}; set automatically by the
 * auto-configuration (no {@code @EnableJpaRepositories(repositoryFactoryBeanClass = ..)} needed).
 */
public class SoftDeleteRepositoryImpl<T extends SoftDeletable, ID>
        extends SimpleJpaRepository<T, ID>
        implements SoftDeleteRepository<T, ID> {

    private final EntityManager entityManager;
    private final JpaEntityInformation<T, ?> entityInformation;

    public SoftDeleteRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
        this.entityManager = entityManager;
        this.entityInformation = entityInformation;
    }

    private volatile SoftDeleteEngine engine;

    private SoftDeleteEngine engine() {
        SoftDeleteEngine e = engine;
        if (e == null) {
            e = SoftDeleteRuntime.engineFor(entityManager);
            engine = e;
        }
        return e;
    }

    private String entityName() {
        return entityInformation.getEntityName();
    }

    private <R> R withTrashed(Supplier<R> action) {
        return engine().withFilters(entityManager, false, false, action);
    }

    private <R> R onlyTrashed(Supplier<R> action) {
        return engine().withFilters(entityManager, false, true, action);
    }

    // ── Lookups that would bypass the filter ───────────────────

    /**
     * {@code EntityManager.find} ignores Hibernate filters, so the row found by the standard lookup (which
     * keeps {@code @Lock}, {@code @EntityGraph} and query hints) is checked against the current scope.
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<T> findById(ID id) {
        Optional<T> found = super.findById(id);
        if (found.isPresent() && !SoftDeleteEngine.visibleInScope(entityManager, found.get())) {
            return Optional.empty();
        }
        return found;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsById(ID id) {
        return findById(id).isPresent();
    }

    // ── Save: REVIVE ───────────────────────────────────────────

    @Override
    @Transactional
    public <S extends T> S save(S entity) {
        if (entityInformation.isNew(entity)) {
            S revived = engine().reviveIfTrashed(entityManager, entity);
            if (revived != null) {
                return revived;
            }
        }
        return super.save(entity);
    }

    // ── Delete → soft delete ───────────────────────────────────

    /**
     * Removes the current row rather than merging the caller's copy first (Spring Data merges, which
     * would write a stale detached copy over a row that is already deleted).
     */
    @Override
    @Transactional
    public void delete(T entity) {
        if (entityInformation.isNew(entity)) {
            return;
        }
        T existing = entityManager.contains(entity) ? entity
                : entityManager.find(entityInformation.getJavaType(), entityInformation.getId(entity));
        if (existing == null) {
            return;
        }
        entityManager.remove(existing);
        entityManager.flush();
        if (existing != entity && entityManager.contains(existing)) {
            entity.setDeletedAt(existing.getDeletedAt());
        }
    }

    @Override
    @Transactional
    public void deleteById(ID id) {
        Optional<T> entity = findByIdWithTrashed(id);
        if (entity.isPresent()) {
            delete(entity.get());
        }
    }

    @Override
    @Transactional
    public void deleteAllById(Iterable<? extends ID> ids) {
        for (ID id : ids) {
            deleteById(id);
        }
    }

    @Override
    @Transactional
    public void deleteAll(Iterable<? extends T> entities) {
        for (T e : entities) {
            delete(e);
        }
    }

    @Override
    @Transactional
    public void deleteAll() {
        for (T e : findAll()) {
            delete(e);
        }
    }

    /** Soft-deletes row by row (tombstones, events, relations); a bulk DELETE only when switched off. */
    @Override
    @Transactional
    public void deleteAllInBatch(Iterable<T> entities) {
        if (!softEnabled()) {
            super.deleteAllInBatch(entities);
            return;
        }
        for (T e : entities) {
            delete(e);
        }
    }

    @Override
    @Transactional
    public void deleteAllByIdInBatch(Iterable<ID> ids) {
        if (!softEnabled()) {
            super.deleteAllByIdInBatch(ids);
            return;
        }
        deleteAllById(ids);
    }

    @Override
    @Transactional
    public void deleteAllInBatch() {
        if (!softEnabled()) {
            super.deleteAllInBatch();
            return;
        }
        deleteAll();
    }

    private boolean softEnabled() {
        return engine().getRegistry().isSoftEnabled(entityInformation.getJavaType());
    }

    // ── Soft Delete ────────────────────────────────────────────

    @Override
    @Transactional
    public void softDelete(T entity) {
        engine().softDelete(entityManager, entity);
    }

    @Override
    @Transactional
    public void softDeleteById(ID id) {
        Optional<T> entity = findByIdWithTrashed(id);
        if (entity.isPresent()) {
            softDelete(entity.get());
        }
    }

    @Override
    @Transactional
    public void softDeleteAllById(Iterable<? extends ID> ids) {
        for (ID id : ids) {
            softDeleteById(id);
        }
    }

    // ── Restore ────────────────────────────────────────────────

    @Override
    @Transactional
    public void restore(T entity) {
        engine().restore(entityManager, entity);
    }

    @Override
    @Transactional
    public void restoreById(ID id) {
        Optional<T> entity = findByIdWithTrashed(id);
        if (entity.isPresent()) {
            restore(entity.get());
        }
    }

    @Override
    @Transactional
    public void restoreAllById(Iterable<? extends ID> ids) {
        for (ID id : ids) {
            restoreById(id);
        }
    }

    @Override
    @Transactional
    public void restoreAllTrashed() {
        for (T e : findAllTrashed()) {
            restore(e);
        }
    }

    // ── Force Delete ───────────────────────────────────────────

    @Override
    @Transactional
    public void forceDelete(T entity) {
        engine().forceDelete(entityManager, entity);
    }

    @Override
    @Transactional
    public void forceDeleteById(ID id) {
        Optional<T> entity = findByIdWithTrashed(id);
        if (entity.isPresent()) {
            forceDelete(entity.get());
        }
    }

    // ── Query Scopes ───────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<T> findAllWithTrashed() {
        return withTrashed(new Supplier<List<T>>() {
            @Override
            public List<T> get() {
                return SoftDeleteRepositoryImpl.super.findAll();
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<T> findByIdWithTrashed(final ID id) {
        return withTrashed(new Supplier<Optional<T>>() {
            @Override
            public Optional<T> get() {
                return findById(id);
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<T> findAllTrashed() {
        return onlyTrashed(new Supplier<List<T>>() {
            @Override
            public List<T> get() {
                return SoftDeleteRepositoryImpl.super.findAll();
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Page<T> findAllTrashed(final Pageable pageable) {
        return onlyTrashed(new Supplier<Page<T>>() {
            @Override
            public Page<T> get() {
                return SoftDeleteRepositoryImpl.super.findAll(pageable);
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public long countWithTrashed() {
        return withTrashed(new Supplier<Long>() {
            @Override
            public Long get() {
                return SoftDeleteRepositoryImpl.super.count();
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public long countTrashed() {
        return onlyTrashed(new Supplier<Long>() {
            @Override
            public Long get() {
                return SoftDeleteRepositoryImpl.super.count();
            }
        });
    }

    // ── Purge ──────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public long countTrashedOlderThan(String retention) {
        final java.time.Instant cutoff = RetentionPeriod.parse(retention).cutoff(engine().now(), engine().purgeZone());
        final TypedQuery<Long> q = entityManager.createQuery("SELECT COUNT(e) FROM " + entityName() + " e WHERE e."
                + SoftDeletable.DELETED_AT_ATTRIBUTE + " < :cutoff", Long.class).setParameter("cutoff", cutoff);
        return withTrashed(new Supplier<Long>() {
            @Override
            public Long get() {
                return q.getSingleResult();
            }
        });
    }

    @Override
    public long purgeTrashedOlderThan(String retention) {
        return engine().getPurger()
                .purge(entityInformation.getJavaType(), RetentionPeriod.parse(retention)).getPurged();
    }
}
