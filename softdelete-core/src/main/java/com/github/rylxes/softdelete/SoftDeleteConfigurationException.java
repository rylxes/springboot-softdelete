package com.github.rylxes.softdelete;

/** The soft-delete setup is invalid; thrown at startup. */
public class SoftDeleteConfigurationException extends SoftDeleteException {

    public SoftDeleteConfigurationException(String message) {
        super(message);
    }
}
