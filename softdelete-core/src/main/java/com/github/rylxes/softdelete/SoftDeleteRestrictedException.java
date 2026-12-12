package com.github.rylxes.softdelete;

/** A delete was refused because of a RESTRICT (or SAFE) relation with active children. */
public class SoftDeleteRestrictedException extends SoftDeleteException {

    public SoftDeleteRestrictedException(String message) {
        super(message);
    }
}
