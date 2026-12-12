package com.github.rylxes.softdelete.support;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.springframework.orm.jpa.EntityManagerFactoryInfo;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Finds the {@link SoftDeleteEngine} of a persistence unit. Spring Data creates repository base
 * classes itself, so they cannot be injected; instead each Hibernate SessionFactory is registered here
 * by the integrator, which keeps several application contexts in one JVM (e.g. cached test contexts)
 * apart.
 */
public final class SoftDeleteRuntime {

    private static final Map<Object, Supplier<SoftDeleteEngine>> ENGINES =
            Collections.synchronizedMap(new WeakHashMap<Object, Supplier<SoftDeleteEngine>>());

    private SoftDeleteRuntime() {
    }

    static void register(SessionFactory sessionFactory, Supplier<SoftDeleteEngine> engine) {
        ENGINES.put(sessionFactory, engine);
    }

    static void unregister(SessionFactory sessionFactory) {
        ENGINES.remove(sessionFactory);
    }

    /** The engine of the persistence unit this EntityManager belongs to. */
    public static SoftDeleteEngine engineFor(EntityManager em) {
        EntityManagerFactory emf = em.getEntityManagerFactory();
        if (emf instanceof EntityManagerFactoryInfo) {
            emf = ((EntityManagerFactoryInfo) emf).getNativeEntityManagerFactory();
        }
        Supplier<SoftDeleteEngine> engine = ENGINES.get(emf);
        if (engine == null) {
            throw new IllegalStateException("Soft delete is not initialised for this persistence unit: "
                    + "is SoftDeleteAutoConfiguration active?");
        }
        return engine.get();
    }
}
