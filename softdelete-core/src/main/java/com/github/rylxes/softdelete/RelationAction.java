package com.github.rylxes.softdelete;

/**
 * What happens to child rows when their parent is deleted. See {@link OnSoftDelete}.
 */
public enum RelationAction {

    /** Use {@code softdelete.relations.default-action}. Only valid on the annotation. */
    DEFAULT,

    /**
     * The default. Soft-deletable children are soft-deleted and restored with the parent.
     * Children that are hard (no soft delete, or switched off) stay; the parent is not purged or
     * force-deleted while they exist. Active rows are never permanently deleted.
     */
    SAFE,

    /** Children follow the parent: soft with a soft delete, permanently with a hard delete. */
    CASCADE,

    /** Deleting a parent that has active children is refused. */
    RESTRICT,

    /** The children's foreign key is set to null. A restore does not re-attach them. */
    DETACH,

    /** Children are left alone (1.x behaviour). */
    NONE
}
