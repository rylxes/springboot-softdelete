package com.github.rylxes.softdelete.support;

import java.util.function.Supplier;

/**
 * The query scope of the current thread: normal (hide trashed rows), with trashed rows, or only
 * trashed rows. Read by every EntityManager when it is created, so the scope also reaches
 * repository calls made outside a transaction.
 */
public final class FilterScope {

    public enum Mode { DEFAULT, WITH_TRASHED, ONLY_TRASHED }

    private static final ThreadLocal<Mode> MODE = new ThreadLocal<Mode>();

    private FilterScope() {
    }

    public static Mode current() {
        Mode mode = MODE.get();
        return mode == null ? Mode.DEFAULT : mode;
    }

    public static <T> T run(Mode mode, Supplier<T> action) {
        Mode previous = MODE.get();
        MODE.set(mode);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                MODE.remove();
            } else {
                MODE.set(previous);
            }
        }
    }
}
