package com.github.rylxes.softdelete.event;

import java.time.Instant;

/** A soft-deleted entity was restored. Published inside the transaction; use {@code @TransactionalEventListener} to act after commit. */
public class EntityRestoredEvent extends SoftDeleteEvent {

    public EntityRestoredEvent(Object entity, Instant at) {
        super(entity, at);
    }
}
