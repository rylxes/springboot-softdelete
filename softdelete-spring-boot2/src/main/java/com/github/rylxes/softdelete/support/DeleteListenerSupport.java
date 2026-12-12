package com.github.rylxes.softdelete.support;

import org.hibernate.Hibernate;
import org.hibernate.event.spi.EventSource;

import java.util.function.Supplier;

/** Version-independent part of {@link SoftDeleteDeleteEventListener}. */
final class DeleteListenerSupport {

    private static final ThreadLocal<int[]> DEPTH = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[1];
        }
    };

    private DeleteListenerSupport() {
    }

    static void handle(Object entity, EventSource session, SoftDeleteRegistry registry,
                       Supplier<SoftDeleteEngine> engine, Runnable hardDelete) {
        if (HardDeleteScope.active() || entity == null) {
            hardDelete.run();
            return;
        }
        Object real = Hibernate.unproxy(entity);
        Class<?> type = real.getClass();
        EntityPolicy policy = registry.policyFor(type);
        boolean soft = policy != null && policy.isEnabled();
        if (!soft && policy == null && registry.relationsOfParent(type).isEmpty()) {
            hardDelete.run();
            return;
        }
        int[] depth = DEPTH.get();
        depth[0]++;
        try {
            if (soft) {
                boolean topLevel = depth[0] == 1 && !SoftDeleteEngine.insideFlushOrCascade(session);
                engine.get().softDeleteFromListener(session, real, topLevel);
            } else {
                engine.get().hardDeleteFromListener(session, real, hardDelete);
            }
        } finally {
            depth[0]--;
            if (depth[0] == 0) {
                DEPTH.remove();
            }
        }
    }
}
