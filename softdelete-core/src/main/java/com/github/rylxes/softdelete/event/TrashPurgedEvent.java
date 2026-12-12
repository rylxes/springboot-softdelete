package com.github.rylxes.softdelete.event;

import org.springframework.context.ApplicationEvent;

import java.time.Instant;

/** One purge run finished for one entity type. The source is the entity class. */
public class TrashPurgedEvent extends ApplicationEvent {

    private final long purged;
    private final Instant cutoff;
    private final boolean dryRun;

    public TrashPurgedEvent(Class<?> entityType, long purged, Instant cutoff, boolean dryRun) {
        super(entityType);
        this.purged = purged;
        this.cutoff = cutoff;
        this.dryRun = dryRun;
    }

    public Class<?> getEntityType() {
        return (Class<?>) getSource();
    }

    /** Rows permanently deleted (or that would be, in a dry run). */
    public long getPurged() {
        return purged;
    }

    public Instant getCutoff() {
        return cutoff;
    }

    public boolean isDryRun() {
        return dryRun;
    }
}
