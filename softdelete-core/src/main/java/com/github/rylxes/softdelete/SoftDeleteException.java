package com.github.rylxes.softdelete;

/** Base class for every exception the library throws. */
public class SoftDeleteException extends RuntimeException {

    public SoftDeleteException(String message) {
        super(message);
    }

    public SoftDeleteException(String message, Throwable cause) {
        super(message, cause);
    }
}
