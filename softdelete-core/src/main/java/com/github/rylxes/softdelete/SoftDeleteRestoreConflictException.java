package com.github.rylxes.softdelete;

/** A restore was refused because an active row already holds the entity's unique values. */
public class SoftDeleteRestoreConflictException extends SoftDeleteException {

    public SoftDeleteRestoreConflictException(String message) {
        super(message);
    }
}
