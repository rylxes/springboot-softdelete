package com.github.rylxes.softdelete.relation;

import com.github.rylxes.softdelete.SoftDeletable;
import com.github.rylxes.softdelete.support.RelationPolicy;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Reports, per relation, child rows that are left pointing at a parent that is in the trash or gone.
 */
public class SoftDeleteOrphanScanner {

    private final SoftDeleteEngine engine;
    private final EntityManager entityManager;
    private final TransactionTemplate tx;

    public SoftDeleteOrphanScanner(SoftDeleteEngine engine, EntityManager entityManager, PlatformTransactionManager tm) {
        this.engine = engine;
        this.entityManager = entityManager;
        this.tx = new TransactionTemplate(tm);
        this.tx.setReadOnly(true);
    }

    /** One entry per relation: relation, action, declared, activeChildrenOfTrashedParent, childrenOfMissingParent. */
    public List<Map<String, Object>> scan() {
        return tx.execute(new TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> doInTransaction(TransactionStatus status) {
                return engine.withFilters(entityManager, false, false, new Supplier<List<Map<String, Object>>>() {
                    @Override
                    public List<Map<String, Object>> get() {
                        List<Map<String, Object>> report = new ArrayList<Map<String, Object>>();
                        for (RelationPolicy r : engine.getRegistry().relations()) {
                            if (!managedHere(r.getChildType())) {
                                continue;
                            }
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("relation", r.describe());
                            row.put("action", r.getAction().name());
                            row.put("declared", r.isDeclared());
                            row.put("activeChildrenOfTrashedParent", activeChildrenOfTrashedParent(r));
                            row.put("childrenOfMissingParent", childrenOfMissingParent(r));
                            report.add(row);
                        }
                        return report;
                    }
                });
            }
        });
    }

    private Long activeChildrenOfTrashedParent(RelationPolicy r) {
        if (engine.getRegistry().policyFor(r.getParentType()) == null) {
            return null;
        }
        String deletedAt = SoftDeletable.DELETED_AT_ATTRIBUTE;
        String jpql = r.getChildAttribute() != null
                ? "SELECT COUNT(c) FROM " + r.getChildEntityName() + " c JOIN c." + r.getChildAttribute() + " p"
                : "SELECT COUNT(c) FROM " + r.getParentEntityName() + " p JOIN p." + r.getParentAttribute() + " c";
        jpql += " WHERE p." + deletedAt + " IS NOT NULL";
        if (engine.getRegistry().policyFor(r.getChildType()) != null) {
            jpql += " AND c." + deletedAt + " IS NULL";
        }
        return entityManager.createQuery(jpql, Long.class).getSingleResult();
    }

    private Long childrenOfMissingParent(RelationPolicy r) {
        if (r.getFkColumn() == null || r.getParentPkColumn() == null) {
            return null;
        }
        Object n = entityManager.createNativeQuery("SELECT COUNT(*) FROM " + r.getChildTable() + " c WHERE c."
                + r.getFkColumn() + " IS NOT NULL AND NOT EXISTS (SELECT 1 FROM " + r.getParentTable() + " p WHERE p."
                + r.getParentPkColumn() + " = c." + r.getFkColumn() + ")").getSingleResult();
        return ((Number) n).longValue();
    }

    private boolean managedHere(Class<?> type) {
        try {
            entityManager.getMetamodel().entity(type);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
