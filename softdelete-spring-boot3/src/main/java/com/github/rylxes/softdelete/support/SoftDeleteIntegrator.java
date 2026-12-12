package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.SoftDeletable;
import com.github.rylxes.softdelete.SoftDeletableEntity;
import com.github.rylxes.softdelete.SoftDeleteConfigurationException;
import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import org.hibernate.MappingException;
import org.hibernate.boot.Metadata;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerGroup;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.DeleteEventListener;
import org.hibernate.event.spi.EventType;
import org.hibernate.integrator.spi.Integrator;
import org.hibernate.internal.FilterConfiguration;
import org.hibernate.mapping.Collection;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.ManyToOne;
import org.hibernate.mapping.OneToMany;
import org.hibernate.mapping.PersistentClass;
import org.hibernate.mapping.Property;
import org.hibernate.service.spi.SessionFactoryServiceRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Runs while each Hibernate SessionFactory is built, before its persisters exist:
 * <ol>
 * <li>resolves every soft-deletable entity's policy into the {@link SoftDeleteRegistry};</li>
 * <li>renames the {@code deletedAt} column to the resolved name and attaches both filters with that
 * column, on entities and on one-to-many collections of soft-deletable entities;</li>
 * <li>records every association where at least one side is soft-deletable, with its action;</li>
 * <li>wraps the DELETE event listeners so every ORM removal goes through {@link SoftDeleteEngine}.</li>
 * </ol>
 */
public class SoftDeleteIntegrator implements Integrator {

    private static final Logger log = LoggerFactory.getLogger(SoftDeleteIntegrator.class);

    private final Supplier<SoftDeleteProperties> propertiesSupplier;
    private final Supplier<SoftDeleteRegistry> registrySupplier;
    private final Supplier<SoftDeleteEngine> engine;
    private SoftDeleteRegistry registry;

    /** Beans are resolved when the SessionFactory is built, not when the integrator is created. */
    public SoftDeleteIntegrator(Supplier<SoftDeleteProperties> properties, Supplier<SoftDeleteRegistry> registry,
                                Supplier<SoftDeleteEngine> engine) {
        this.propertiesSupplier = properties;
        this.registrySupplier = registry;
        this.engine = engine;
    }

    @Override
    public void integrate(Metadata metadata, SessionFactoryImplementor sessionFactory,
                          SessionFactoryServiceRegistry serviceRegistry) {
        this.registry = registrySupplier.get();
        PolicyResolver resolver = new PolicyResolver(propertiesSupplier.get());
        Set<String> known = new LinkedHashSet<String>();

        for (final PersistentClass pc : metadata.getEntityBindings()) {
            Class<?> type = pc.getMappedClass();
            if (type == null) {
                continue;
            }
            String entityName = pc.getJpaEntityName();
            String table = pc.getRootClass().getTable().getName();
            known.add(table);
            known.add(entityName);
            if (!SoftDeletable.class.isAssignableFrom(type)) {
                if (resolver.isExplicitlyEnabled(table, entityName)) {
                    throw new SoftDeleteConfigurationException("softdelete.tables: '" + entityName
                            + "' cannot be switched on: it does not extend SoftDeletableEntity (no soft-delete column).");
                }
                continue;
            }
            String column = resolver.resolveColumn(pc.getRootClass().getMappedClass());
            if (pc.getSuperclass() == null) {
                Property deletedAt = property(pc, SoftDeletable.DELETED_AT_ATTRIBUTE);
                if (deletedAt == null) {
                    throw new SoftDeleteConfigurationException("Entity " + entityName
                            + " implements SoftDeletable but maps no 'deletedAt' attribute; extend SoftDeletableEntity.");
                }
                Column col = HibernateCompat.columns(deletedAt.getValue()).get(0);
                if (!col.getName().equals(column)) {
                    col.setName(column);
                }
                addFilter(pc, SoftDeletableEntity.FILTER_NAME, column + " IS NULL");
                addFilter(pc, SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME, column + " IS NOT NULL");
            }
            String idAttribute = pc.getIdentifierProperty() == null ? "id" : pc.getIdentifierProperty().getName();
            registry.register(resolver.resolve(type, entityName, table, idAttribute, new PolicyResolver.ColumnLengths() {
                @Override
                public int lengthOf(Field field) {
                    Property p = property(pc, field.getName());
                    if (p == null || HibernateCompat.columns(p.getValue()).isEmpty()) {
                        return 255;
                    }
                    return HibernateCompat.length(HibernateCompat.columns(p.getValue()).get(0));
                }
            }));
        }

        for (Collection c : metadata.getCollectionBindings()) {
            if (c.isOneToMany()) {
                PersistentClass child = ((OneToMany) c.getElement()).getAssociatedClass();
                EntityPolicy policy = child == null ? null : registry.policyFor(child.getMappedClass());
                if (policy != null) {
                    addFilter(c, SoftDeletableEntity.FILTER_NAME, policy.getColumn() + " IS NULL");
                    addFilter(c, SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME, policy.getColumn() + " IS NOT NULL");
                }
            } else if (c.getElement() instanceof ManyToOne) {
                // join table: @ManyToMany, or a unidirectional @OneToMany with @JoinTable
                PersistentClass child = metadata.getEntityBinding(((ManyToOne) c.getElement()).getReferencedEntityName());
                EntityPolicy policy = child == null ? null : registry.policyFor(child.getMappedClass());
                if (policy != null) {
                    c.addManyToManyFilter(SoftDeletableEntity.FILTER_NAME, policy.getColumn() + " IS NULL", true,
                            Collections.<String, String>emptyMap(), Collections.<String, String>emptyMap());
                    c.addManyToManyFilter(SoftDeletableEntity.ONLY_TRASHED_FILTER_NAME, policy.getColumn() + " IS NOT NULL",
                            true, Collections.<String, String>emptyMap(), Collections.<String, String>emptyMap());
                }
            }
        }

        registerRelations(metadata, resolver);

        for (String key : resolver.unknownTableKeys(known)) {
            log.warn("softdelete.tables.{} matches no entity or table; check the name", key);
        }

        EventListenerRegistry listeners = serviceRegistry.getService(EventListenerRegistry.class);
        EventListenerGroup<DeleteEventListener> group = listeners.getEventListenerGroup(EventType.DELETE);
        List<DeleteEventListener> originals = new ArrayList<DeleteEventListener>();
        for (DeleteEventListener l : group.listeners()) {
            if (!(l instanceof SoftDeleteDeleteEventListener)) {
                originals.add(l);
            }
        }
        group.clearListeners();
        group.appendListener(new SoftDeleteDeleteEventListener(originals, registry, engine));
        SoftDeleteRuntime.register(sessionFactory, engine);
    }

    @Override
    public void disintegrate(SessionFactoryImplementor sessionFactory, SessionFactoryServiceRegistry serviceRegistry) {
        SoftDeleteRuntime.unregister(sessionFactory);
    }

    private void registerRelations(Metadata metadata, PolicyResolver resolver) {
        for (PersistentClass childPc : metadata.getEntityBindings()) {
            Class<?> childType = childPc.getMappedClass();
            if (childType == null) {
                continue;
            }
            for (Property prop : HibernateCompat.declaredProperties(childPc)) {
                if (!(prop.getValue() instanceof ManyToOne)) {
                    continue;
                }
                ManyToOne m2o = (ManyToOne) prop.getValue();
                PersistentClass parentPc = metadata.getEntityBinding(m2o.getReferencedEntityName());
                if (parentPc == null || parentPc.getMappedClass() == null) {
                    continue;
                }
                Class<?> parentType = parentPc.getMappedClass();
                if (!isSoft(childType) && !isSoft(parentType)) {
                    continue;
                }
                List<Column> fk = HibernateCompat.columns(m2o);
                Collection inverse = inverseCollection(metadata, parentPc, childPc, fk);
                String parentAttr = inverse == null ? null : collectionAttribute(inverse);
                register(resolver, parentPc, childPc, prop.getName(), parentAttr, fk);
            }
        }
        for (Collection c : metadata.getCollectionBindings()) {
            if (!c.isOneToMany() || c.isInverse()) {
                continue;
            }
            PersistentClass childPc = ((OneToMany) c.getElement()).getAssociatedClass();
            PersistentClass parentPc = c.getOwner();
            if (childPc == null || parentPc == null || childPc.getMappedClass() == null || parentPc.getMappedClass() == null) {
                continue;
            }
            if (!isSoft(childPc.getMappedClass()) && !isSoft(parentPc.getMappedClass())) {
                continue;
            }
            register(resolver, parentPc, childPc, null, collectionAttribute(c), HibernateCompat.columns(c.getKey()));
        }
    }

    private void register(PolicyResolver resolver, PersistentClass parentPc, PersistentClass childPc,
                          String childAttr, String parentAttr, List<Column> fk) {
        Class<?> parentType = parentPc.getMappedClass();
        Class<?> childType = childPc.getMappedClass();
        Field childField = childAttr == null ? null : field(childType, childAttr);
        Field parentField = parentAttr == null ? null : field(parentType, parentAttr);
        PolicyResolver.Resolved resolved = resolver.resolveAction(childAttr, childField, parentAttr, parentField,
                childPc.getJpaEntityName(), parentPc.getJpaEntityName());
        List<Column> pk = HibernateCompat.columns(parentPc.getIdentifier());
        RelationPolicy relation = new RelationPolicy(parentType, parentPc.getJpaEntityName(), childType,
                childPc.getJpaEntityName(), childAttr, parentAttr, childField, parentField, resolved.getAction(),
                resolved.isDeclared(), childPc.getTable().getName(), fk.size() == 1 ? fk.get(0).getName() : null,
                parentPc.getRootClass().getTable().getName(), pk.size() == 1 ? pk.get(0).getName() : null);
        registry.register(relation);
        if (isSoft(childType) != isSoft(parentType)) {
            log.info("Soft delete: mixed relation {} (child {}, parent {}) uses action {}{}", relation.describe(),
                    isSoft(childType) ? "soft" : "hard", isSoft(parentType) ? "soft" : "hard", resolved.getAction(),
                    resolved.isDeclared() ? "" : " (default)");
        }
    }

    private boolean isSoft(Class<?> type) {
        return registry.policyFor(type) != null;
    }

    private static Collection inverseCollection(Metadata metadata, PersistentClass parentPc, PersistentClass childPc,
                                                List<Column> fk) {
        for (Collection c : metadata.getCollectionBindings()) {
            if (!c.isOneToMany() || !c.isInverse() || c.getOwner() == null) {
                continue;
            }
            if (!c.getOwner().getEntityName().equals(parentPc.getEntityName())) {
                continue;
            }
            PersistentClass element = ((OneToMany) c.getElement()).getAssociatedClass();
            if (element == null || !element.getEntityName().equals(childPc.getEntityName())) {
                continue;
            }
            if (sameColumns(HibernateCompat.columns(c.getKey()), fk)) {
                return c;
            }
        }
        return null;
    }

    private static boolean sameColumns(List<Column> a, List<Column> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).getName().equalsIgnoreCase(b.get(i).getName())) {
                return false;
            }
        }
        return true;
    }

    private static String collectionAttribute(Collection c) {
        String role = c.getRole();
        String owner = c.getOwnerEntityName();
        return role.startsWith(owner + ".") ? role.substring(owner.length() + 1) : role.substring(role.lastIndexOf('.') + 1);
    }

    private static Property property(PersistentClass pc, String name) {
        try {
            return pc.getProperty(name);
        } catch (MappingException e) {
            return null;
        }
    }

    private static Field field(Class<?> type, String name) {
        for (Field f : PolicyResolver.allFields(type)) {
            if (f.getName().equals(name)) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    private static void addFilter(PersistentClass pc, String name, String condition) {
        for (Object existing : pc.getFilters()) {
            if (((FilterConfiguration) existing).getName().equals(name)) {
                return;
            }
        }
        pc.addFilter(name, condition, true, Collections.<String, String>emptyMap(), Collections.<String, String>emptyMap());
    }

    private static void addFilter(Collection c, String name, String condition) {
        for (Object existing : c.getFilters()) {
            if (((FilterConfiguration) existing).getName().equals(name)) {
                return;
            }
        }
        c.addFilter(name, condition, true, Collections.<String, String>emptyMap(), Collections.<String, String>emptyMap());
    }
}
