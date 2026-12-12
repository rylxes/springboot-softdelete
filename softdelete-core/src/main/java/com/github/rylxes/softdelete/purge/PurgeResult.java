package com.github.rylxes.softdelete.purge;

import java.time.Instant;

/** Outcome of purging one entity type. */
public final class PurgeResult {

    private final Class<?> entityType;
    private final Instant cutoff;
    private final long purged;
    private final long postponed;
    private final long failed;
    private final boolean dryRun;

    public PurgeResult(Class<?> entityType, Instant cutoff, long purged, long postponed, long failed, boolean dryRun) {
        this.entityType = entityType;
        this.cutoff = cutoff;
        this.purged = purged;
        this.postponed = postponed;
        this.failed = failed;
        this.dryRun = dryRun;
    }

    public Class<?> getEntityType() {
        return entityType;
    }

    /** Rows deleted before this instant were eligible ({@code null} for retention 'never'). */
    public Instant getCutoff() {
        return cutoff;
    }

    /** Rows permanently deleted, or eligible rows counted in a dry run. */
    public long getPurged() {
        return purged;
    }

    /** Rows kept because related rows must stay (see the relation rules). Retried on later runs. */
    public long getPostponed() {
        return postponed;
    }

    /** Rows whose delete failed (e.g. a foreign key the library does not know about). Logged. */
    public long getFailed() {
        return failed;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    @Override
    public String toString() {
        return entityType.getSimpleName() + ": purged=" + purged + ", postponed=" + postponed + ", failed="
                + failed + (dryRun ? " (dry run)" : "") + ", cutoff=" + cutoff;
    }
}
