package com.github.rylxes.softdelete;

import com.github.rylxes.softdelete.support.FilterScope;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import jakarta.persistence.EntityManager;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Scopes for any query — derived ({@code findByEmail}), {@code @Query} JPQL, Criteria or the
 * EntityManager:
 *
 * <pre>
 * Optional&lt;User&gt; any = SoftDelete.withTrashed(() -&gt; users.findByEmail(email));
 * List&lt;User&gt; trash = SoftDelete.onlyTrashed(() -&gt; users.findByRole(role));
 * </pre>
 * <p>
 * Applies to EntityManagers already bound to the current transaction and to any created during the
 * call; the previous state is restored afterwards. Works inside and outside transactions.
 */
public final class SoftDelete {

    private SoftDelete() {
    }

    /** Runs the action with soft-deleted rows included. */
    public static <T> T withTrashed(Supplier<T> action) {
        return run(FilterScope.Mode.WITH_TRASHED, action);
    }

    /** Runs the action seeing only soft-deleted rows. */
    public static <T> T onlyTrashed(Supplier<T> action) {
        return run(FilterScope.Mode.ONLY_TRASHED, action);
    }

    public static void withTrashed(final Runnable action) {
        withTrashed(new Supplier<Void>() {
            @Override
            public Void get() {
                action.run();
                return null;
            }
        });
    }

    private static <T> T run(final FilterScope.Mode mode, final Supplier<T> action) {
        return FilterScope.run(mode, new Supplier<T>() {
            @Override
            public T get() {
                return applyToBound(boundEntityManagers(), 0, mode, action);
            }
        });
    }

    /** Applies the scope to each bound EntityManager in turn (nesting restores each one). */
    private static <T> T applyToBound(final List<EntityManager> ems, final int i, final FilterScope.Mode mode,
                                      final Supplier<T> action) {
        if (i == ems.size()) {
            return action.get();
        }
        EntityManager em = ems.get(i);
        return SoftDeleteEngine.withScope(em, mode, new Supplier<T>() {
            @Override
            public T get() {
                return applyToBound(ems, i + 1, mode, action);
            }
        });
    }

    private static List<EntityManager> boundEntityManagers() {
        // Includes EntityManagers bound without a transaction (Open Session in View).
        List<EntityManager> ems = new ArrayList<EntityManager>();
        for (Object resource : TransactionSynchronizationManager.getResourceMap().values()) {
            if (resource instanceof EntityManagerHolder) {
                ems.add(((EntityManagerHolder) resource).getEntityManager());
            }
        }
        return ems;
    }
}
