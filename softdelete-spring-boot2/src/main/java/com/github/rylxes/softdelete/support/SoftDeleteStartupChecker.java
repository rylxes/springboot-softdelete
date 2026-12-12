package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.SoftDeleteConfigurationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Checks once at startup, for each soft-deletable table found in the database, that the resolved
 * soft-delete column exists, and that no deleted rows are stranded in a legacy {@code deleted_at}
 * column (1.x never honoured {@code @SoftDeleteColumn} / {@code softdelete.column-name}).
 * Tables not found (another datasource, not created yet) are skipped.
 * Switch off with {@code softdelete.startup-check.enabled=false}.
 */
public class SoftDeleteStartupChecker implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(SoftDeleteStartupChecker.class);
    private static final String LEGACY = "deleted_at";

    private final SoftDeleteRegistry registry;
    private final DataSource dataSource;

    public SoftDeleteStartupChecker(SoftDeleteRegistry registry, DataSource dataSource) {
        this.registry = registry;
        this.dataSource = dataSource;
    }

    @Override
    public void afterSingletonsInstantiated() {
        try (Connection c = dataSource.getConnection()) {
            DatabaseMetaData meta = c.getMetaData();
            Set<String> checked = new HashSet<String>();
            for (EntityPolicy p : registry.policies()) {
                if (!checked.add(p.getTable() + "." + p.getColumn())) {
                    continue;
                }
                Set<String> columns = columns(meta, c, p.getTable());
                if (columns.isEmpty()) {
                    log.debug("Soft delete startup check: table {} not found; skipped", p.getTable());
                    continue;
                }
                String column = p.getColumn().toLowerCase(Locale.ROOT);
                if (!columns.contains(column)) {
                    throw new SoftDeleteConfigurationException("Table " + p.getTable() + " has no column '"
                            + p.getColumn() + "' for soft delete of " + p.getEntityName()
                            + ". Add it (e.g. ALTER TABLE " + p.getTable() + " ADD " + p.getColumn()
                            + " TIMESTAMP NULL) or set softdelete.startup-check.enabled=false.");
                }
                if (!column.equals(LEGACY) && columns.contains(LEGACY)) {
                    long stranded = countLegacy(c, p.getTable());
                    if (stranded > 0) {
                        throw new SoftDeleteConfigurationException("Table " + p.getTable() + " has " + stranded
                                + " deleted row(s) in '" + LEGACY + "' but soft delete now uses '" + p.getColumn()
                                + "' (1.x ignored @SoftDeleteColumn / softdelete.column-name). Copy them across first: UPDATE "
                                + p.getTable() + " SET " + p.getColumn() + " = " + LEGACY + " WHERE " + LEGACY
                                + " IS NOT NULL AND " + p.getColumn() + " IS NULL; then drop " + LEGACY
                                + ". Or set softdelete.startup-check.enabled=false.");
                    }
                }
            }
        } catch (SQLException e) {
            log.warn("Soft delete startup check could not read database metadata: {}", e.getMessage());
        }
    }

    private static Set<String> columns(DatabaseMetaData meta, Connection c, String table) throws SQLException {
        Set<String> result = new HashSet<String>();
        String bare = table.replace("`", "").replace("\"", "");
        for (String candidate : new String[]{bare, bare.toUpperCase(Locale.ROOT), bare.toLowerCase(Locale.ROOT)}) {
            try (ResultSet rs = meta.getColumns(c.getCatalog(), null, candidate, null)) {
                while (rs.next()) {
                    result.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                }
            }
            if (!result.isEmpty()) {
                return result;
            }
        }
        return result;
    }

    private static long countLegacy(Connection c, String table) throws SQLException {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table + " WHERE " + LEGACY + " IS NOT NULL")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }
}
