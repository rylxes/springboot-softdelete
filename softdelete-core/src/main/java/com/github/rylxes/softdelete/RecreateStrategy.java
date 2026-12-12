package com.github.rylxes.softdelete;

/**
 * What happens when a record is created whose {@link SoftDeleteUnique} values match a
 * soft-deleted row.
 */
public enum RecreateStrategy {

    /**
     * On soft delete, each {@code @SoftDeleteUnique} String field gets a tombstone suffix
     * ({@code ada@x.com} becomes {@code ada@x.com~del~lq3k9x2a}), so the value is free for a new
     * row. Restore removes the suffix again.
     */
    FREE_UNIQUE,

    /**
     * {@code save()} of a new entity whose unique values match a trashed row brings that row back:
     * the new values are copied onto it, {@code deleted_at} is cleared, and its id is kept.
     */
    REVIVE
}
