package com.github.rylxes.softdelete;

import java.time.Instant;

/**
 * Contract for any entity that supports soft deletion.
 * <p>
 * Extend {@code SoftDeletableEntity} (Boot 2 or Boot 3 module) rather than implementing this
 * directly: the base class carries the column mapping and the Hibernate filter definitions.
 * An entity that implements this interface directly must map a {@code deletedAt} attribute.
 */
public interface SoftDeletable {

    /** Name of the JPA attribute that holds the deletion timestamp. */
    String DELETED_AT_ATTRIBUTE = "deletedAt";

    Instant getDeletedAt();

    void setDeletedAt(Instant deletedAt);

    /**
     * Returns {@code true} if this entity has been soft-deleted.
     */
    default boolean isDeleted() {
        return getDeletedAt() != null;
    }
}
