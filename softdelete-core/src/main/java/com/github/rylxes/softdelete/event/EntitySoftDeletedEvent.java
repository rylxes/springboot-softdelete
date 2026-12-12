package com.github.rylxes.softdelete.event;

import java.time.Instant;

/** An entity was soft-deleted. Published inside the transaction; use {@code @TransactionalEventListener} to act after commit. */
public class EntitySoftDeletedEvent extends SoftDeleteEvent {

    public EntitySoftDeletedEvent(Object entity, Instant at) {
        super(entity, at);
    }
}
