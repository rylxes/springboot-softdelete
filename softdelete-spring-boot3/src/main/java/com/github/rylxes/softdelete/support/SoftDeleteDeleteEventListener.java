package com.github.rylxes.softdelete.support;

import org.hibernate.HibernateException;
import org.hibernate.event.spi.DeleteContext;
import org.hibernate.event.spi.DeleteEvent;
import org.hibernate.event.spi.DeleteEventListener;

import java.util.List;
import java.util.function.Supplier;

/**
 * Replaces Hibernate's DELETE listeners. Every removal of a soft-deletable, switched-on entity —
 * {@code em.remove}, derived {@code deleteBy..}, {@code cascade = REMOVE}, orphan removal — becomes
 * a soft delete. Everything else is handed to the original listeners, after relation handling for
 * parents of soft-deletable rows.
 * <p>
 * Hibernate 6 signature ({@link DeleteContext}). The Boot 2 copy takes {@code java.util.Set}; this
 * file is <b>not</b> mirrored verbatim.
 */
final class SoftDeleteDeleteEventListener implements DeleteEventListener {

    private final List<DeleteEventListener> originals;
    private final SoftDeleteRegistry registry;
    private final Supplier<SoftDeleteEngine> engine;

    SoftDeleteDeleteEventListener(List<DeleteEventListener> originals, SoftDeleteRegistry registry,
                                  Supplier<SoftDeleteEngine> engine) {
        this.originals = originals;
        this.registry = registry;
        this.engine = engine;
    }

    @Override
    public void onDelete(final DeleteEvent event) throws HibernateException {
        handle(event, new Runnable() {
            @Override
            public void run() {
                for (DeleteEventListener l : originals) {
                    l.onDelete(event);
                }
            }
        });
    }

    @Override
    public void onDelete(final DeleteEvent event, final DeleteContext transientEntities) throws HibernateException {
        handle(event, new Runnable() {
            @Override
            public void run() {
                for (DeleteEventListener l : originals) {
                    l.onDelete(event, transientEntities);
                }
            }
        });
    }

    private void handle(DeleteEvent event, Runnable hardDelete) {
        DeleteListenerSupport.handle(event.getObject(), event.getSession(), registry, engine, hardDelete);
    }
}
