package com.github.rylxes.softdelete.support;

import java.util.function.Supplier;

/**
 * Marks the current thread as performing a permanent delete, so the delete-event listener lets
 * Hibernate remove rows instead of turning the removal into a soft delete. Used by force-delete,
 * purge, switched-off tables and the hard-delete steps of relation handling. Nested JPA cascades
 * from a hard-deleted parent are therefore hard too.
 */
public final class HardDeleteScope {

    private static final ThreadLocal<int[]> DEPTH = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[1];
        }
    };

    private HardDeleteScope() {
    }

    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }

    public static <T> T run(Supplier<T> action) {
        int[] depth = DEPTH.get();
        depth[0]++;
        try {
            return action.get();
        } finally {
            depth[0]--;
            if (depth[0] == 0) {
                DEPTH.remove();
            }
        }
    }

    public static void run(final Runnable action) {
        run(new Supplier<Void>() {
            @Override
            public Void get() {
                action.run();
                return null;
            }
        });
    }
}
