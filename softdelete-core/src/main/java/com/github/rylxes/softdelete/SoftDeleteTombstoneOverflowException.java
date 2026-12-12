package com.github.rylxes.softdelete;

/** A unique value plus its tombstone suffix would not fit in the column; nothing was changed. */
public class SoftDeleteTombstoneOverflowException extends SoftDeleteException {

    public SoftDeleteTombstoneOverflowException(String message) {
        super(message);
    }
}
