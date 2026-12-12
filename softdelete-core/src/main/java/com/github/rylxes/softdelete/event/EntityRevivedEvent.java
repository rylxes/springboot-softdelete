package com.github.rylxes.softdelete.event;

import java.time.Instant;

/** A trashed row was brought back by save() under the REVIVE strategy. Published inside the transaction; use {@code @TransactionalEventListener} to act after commit. */
public class EntityRevivedEvent extends SoftDeleteEvent {

    public EntityRevivedEvent(Object entity, Instant at) {
        super(entity, at);
    }
}
