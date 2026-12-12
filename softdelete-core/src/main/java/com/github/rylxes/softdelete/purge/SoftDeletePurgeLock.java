package com.github.rylxes.softdelete.purge;

/**
 * Optional guard for the scheduled purge when several instances run. Define a bean (backed by
 * ShedLock, a DB row lock, ...) to make sure one instance purges at a time. Without one, every
 * instance purges; that is safe, as rows already removed are skipped.
 */
public interface SoftDeletePurgeLock {

    /** Try to take the lock; {@code false} skips this run. */
    boolean tryAcquire();

    void release();
}
