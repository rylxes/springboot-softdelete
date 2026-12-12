package com.github.rylxes.softdelete.event;

import java.time.Instant;

/** An entity was permanently deleted (force delete, switched-off table, or a hard relation step; not purge). Published inside the transaction; use {@code @TransactionalEventListener} to act after commit. */
public class EntityForceDeletedEvent extends SoftDeleteEvent {

    public EntityForceDeletedEvent(Object entity, Instant at) {
        super(entity, at);
    }
}
