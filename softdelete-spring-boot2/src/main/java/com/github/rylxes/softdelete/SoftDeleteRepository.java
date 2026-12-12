package com.github.rylxes.softdelete;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import java.util.List;
import java.util.Optional;

/**
 * JPA repository with Laravel-style soft-delete operations. Extend it instead of {@link JpaRepository}:
 *
 * <pre>
 * public interface PostRepository extends SoftDeleteRepository&lt;Post, Long&gt; {
 * }
 * </pre>
 * <p>
 * {@code delete*} methods soft-delete (or hard-delete when the table is switched off);
 * every query, including derived ones such as {@code findByEmail}, excludes soft-deleted rows.
 * {@code save} of a new entity follows the entity's {@link RecreateStrategy}.
 *
 * @param <T>  entity type (must implement {@link SoftDeletable})
 * @param <ID> primary key type
 */
@NoRepositoryBean
public interface SoftDeleteRepository<T extends SoftDeletable, ID> extends JpaRepository<T, ID> {

    // ── Soft Delete ────────────────────────────────────────────────

    /**
     * Soft-delete the entity. Unlike {@code delete}, throws {@link SoftDeleteDisabledException} when
     * soft delete is switched off for the table.
     */
    void softDelete(T entity);

    /** Soft-delete the entity with the given id (no-op if absent or already deleted). */
    void softDeleteById(ID id);

    /** Soft-delete every entity with the given ids. */
    void softDeleteAllById(Iterable<? extends ID> ids);

    // ── Restore ────────────────────────────────────────────────────

    /**
     * Restore a soft-deleted entity, and the children deleted with it. Throws
     * {@link SoftDeleteRestoreConflictException} if an active row already holds its unique values.
     */
    void restore(T entity);

    /** Restore a soft-deleted entity by its id. */
    void restoreById(ID id);

    /** Restore every soft-deleted entity with the given ids. */
    void restoreAllById(Iterable<? extends ID> ids);

    /** Restore every soft-deleted entity of this type. */
    void restoreAllTrashed();

    // ── Force Delete ───────────────────────────────────────────────

    /** Permanently remove the entity, applying the relation rules to its children. */
    void forceDelete(T entity);

    /** Permanently remove the entity with the given id (deleted or not). */
    void forceDeleteById(ID id);

    // ── Query Scopes ───────────────────────────────────────────────

    /** All entities, including soft-deleted ones ({@code withTrashed()}). */
    List<T> findAllWithTrashed();

    /** Find by id including soft-deleted entities ({@code withTrashed()->find(id)}). */
    Optional<T> findByIdWithTrashed(ID id);

    /** Only soft-deleted entities ({@code onlyTrashed()}). */
    List<T> findAllTrashed();

    /** A page of soft-deleted entities. */
    Page<T> findAllTrashed(Pageable pageable);

    /** Count all entities including soft-deleted ones. */
    long countWithTrashed();

    /** Count only soft-deleted entities. */
    long countTrashed();

    // ── Purge ──────────────────────────────────────────────────────

    /** Count soft-deleted rows older than the retention, e.g. "90d", "6M", "1y". */
    long countTrashedOlderThan(String retention);

    /**
     * Permanently delete soft-deleted rows older than the retention (e.g. "6M"), following the relation
     * rules. Runs even when {@code softdelete.purge.enabled} is false.
     *
     * @return rows permanently deleted
     */
    long purgeTrashedOlderThan(String retention);
}
