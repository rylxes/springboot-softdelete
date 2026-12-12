package com.github.rylxes.softdelete.actuator;

import com.github.rylxes.softdelete.SoftDeletable;
import com.github.rylxes.softdelete.relation.SoftDeleteOrphanScanner;
import com.github.rylxes.softdelete.support.EntityPolicy;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import jakarta.persistence.EntityManager;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * {@code GET /actuator/softdelete}: per entity, trashed and purge-eligible counts and the effective
 * settings; per relation, the orphan report. Read-only.
 */
@Endpoint(id = "softdelete")
public class SoftDeleteEndpoint {

    private final SoftDeleteEngine engine;
    private final EntityManager entityManager;
    private final SoftDeleteOrphanScanner orphans;
    private final TransactionTemplate tx;

    public SoftDeleteEndpoint(SoftDeleteEngine engine, EntityManager entityManager, SoftDeleteOrphanScanner orphans,
                              PlatformTransactionManager tm) {
        this.engine = engine;
        this.entityManager = entityManager;
        this.orphans = orphans;
        this.tx = new TransactionTemplate(tm);
        this.tx.setReadOnly(true);
    }

    @ReadOperation
    public Map<String, Object> softdelete() {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("entities", entities());
        body.put("relations", orphans.scan());
        return body;
    }

    private List<Map<String, Object>> entities() {
        return tx.execute(new TransactionCallback<List<Map<String, Object>>>() {
            @Override
            public List<Map<String, Object>> doInTransaction(TransactionStatus status) {
                return engine.withFilters(entityManager, false, false, new Supplier<List<Map<String, Object>>>() {
                    @Override
                    public List<Map<String, Object>> get() {
                        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
                        Instant now = engine.now();
                        for (EntityPolicy p : engine.getRegistry().policies()) {
                            try {
                                entityManager.getMetamodel().entity(p.getType());
                            } catch (IllegalArgumentException e) {
                                continue;
                            }
                            String base = "SELECT COUNT(e) FROM " + p.getEntityName() + " e WHERE e."
                                    + SoftDeletable.DELETED_AT_ATTRIBUTE;
                            Map<String, Object> row = new LinkedHashMap<String, Object>();
                            row.put("entity", p.getEntityName());
                            row.put("table", p.getTable());
                            row.put("column", p.getColumn());
                            row.put("enabled", p.isEnabled());
                            row.put("retention", p.getRetention().toString());
                            row.put("recreateStrategy", p.getStrategy().name());
                            row.put("trashed", entityManager.createQuery(base + " IS NOT NULL", Long.class).getSingleResult());
                            row.put("purgeEligible", p.getRetention().isNever() ? Long.valueOf(0)
                                    : entityManager.createQuery(base + " < :cutoff", Long.class)
                                    .setParameter("cutoff", p.getRetention().cutoff(now, engine.purgeZone()))
                                    .getSingleResult());
                            list.add(row);
                        }
                        return list;
                    }
                });
            }
        });
    }
}
