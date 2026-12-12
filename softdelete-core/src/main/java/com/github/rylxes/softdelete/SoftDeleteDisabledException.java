package com.github.rylxes.softdelete;

/** An explicit soft delete was requested on an entity whose soft delete is switched off. */
public class SoftDeleteDisabledException extends SoftDeleteException {

    public SoftDeleteDisabledException(String message) {
        super(message);
    }
}
