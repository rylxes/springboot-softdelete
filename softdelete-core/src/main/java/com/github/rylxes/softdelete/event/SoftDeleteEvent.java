package com.github.rylxes.softdelete.event;

import org.springframework.context.ApplicationEvent;

import java.time.Instant;

/** Base class of the per-entity events. The source is the entity. */
public abstract class SoftDeleteEvent extends ApplicationEvent {

    private final Instant at;

    protected SoftDeleteEvent(Object entity, Instant at) {
        super(entity);
        this.at = at;
    }

    public Object getEntity() {
        return getSource();
    }

    /** When it happened (for a soft delete, the {@code deleted_at} value written). */
    public Instant getAt() {
        return at;
    }
}
