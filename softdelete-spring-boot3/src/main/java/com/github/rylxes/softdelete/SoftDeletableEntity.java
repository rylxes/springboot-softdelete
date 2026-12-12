package com.github.rylxes.softdelete;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.FilterDefs;

import java.time.Instant;

/**
 * Base mapped superclass that adds soft-delete support to any JPA entity, like Laravel's
 * {@code SoftDeletes} trait:
 *
 * <pre>
 * {@literal @}Entity
 * public class Post extends SoftDeletableEntity {
 *     private String title;
 * }
 * </pre>
 * <p>
 * The column is {@code deleted_at} unless {@link SoftDeleteColumn @SoftDeleteColumn} or
 * {@code softdelete.column-name} says otherwise; the library renames the column and attaches the
 * filters at startup, so queries exclude soft-deleted rows automatically.
 */
@MappedSuperclass
@FilterDefs({
        @FilterDef(name = SoftDeletableEntity.FILTER_NAME, defaultCondition = "deleted_at IS NULL"),
        @FilterDef(name = SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME, defaultCondition = "deleted_at IS NOT NULL")
})
public abstract class SoftDeletableEntity implements SoftDeletable {

    /** Hides soft-deleted rows. Enabled on every EntityManager. */
    public static final String FILTER_NAME = "softDeleteFilter";

    /** Shows only soft-deleted rows. Enabled by {@code SoftDelete.onlyTrashed(..)}. */
    public static final String ONLY_TRASHED_FILTER_NAME = "softDeleteOnlyTrashedFilter";

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Override
    public Instant getDeletedAt() {
        return deletedAt;
    }

    @Override
    public void setDeletedAt(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }
}
