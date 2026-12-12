package com.github.rylxes.softdelete.config;

import com.github.rylxes.softdelete.RecreateStrategy;
import com.github.rylxes.softdelete.RelationAction;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuration properties for the soft-delete library ({@code softdelete.*}).
 */
@ConfigurationProperties(prefix = "softdelete")
public class SoftDeleteProperties {

    /**
     * Default column for the soft-delete timestamp. {@code @SoftDeleteColumn} overrides it per entity.
     */
    private String columnName = "deleted_at";

    /**
     * Whether soft delete is on for entities that support it. {@code tables.<name>.enabled}
     * overrides it per table.
     */
    private boolean defaultEnabled = true;

    /**
     * Per-table settings. The key is the table name or the entity name, compared ignoring case,
     * '-' and '_'.
     */
    private Map<String, TableSettings> tables = new LinkedHashMap<String, TableSettings>();

    private final Recreate recreate = new Recreate();

    private final Purge purge = new Purge();

    private final Relations relations = new Relations();

    private final StartupCheck startupCheck = new StartupCheck();

    private final Actuator actuator = new Actuator();

    public String getColumnName() {
        return columnName;
    }

    public void setColumnName(String columnName) {
        this.columnName = columnName;
    }

    public boolean isDefaultEnabled() {
        return defaultEnabled;
    }

    public void setDefaultEnabled(boolean defaultEnabled) {
        this.defaultEnabled = defaultEnabled;
    }

    public Map<String, TableSettings> getTables() {
        return tables;
    }

    public void setTables(Map<String, TableSettings> tables) {
        this.tables = tables;
    }

    public Recreate getRecreate() {
        return recreate;
    }

    public Purge getPurge() {
        return purge;
    }

    public Relations getRelations() {
        return relations;
    }

    public StartupCheck getStartupCheck() {
        return startupCheck;
    }

    public Actuator getActuator() {
        return actuator;
    }

    /** Settings for one table. Unset values fall back to the entity's annotations, then the globals. */
    public static class TableSettings {

        /** Switch soft delete on or off for this table. */
        private Boolean enabled;

        /** Purge retention for this table, e.g. 90d, 6M, 1y, never. */
        private String retention;

        /** Recreate strategy for this table. */
        private RecreateStrategy recreateStrategy;

        public Boolean getEnabled() {
            return enabled;
        }

        public void setEnabled(Boolean enabled) {
            this.enabled = enabled;
        }

        public String getRetention() {
            return retention;
        }

        public void setRetention(String retention) {
            this.retention = retention;
        }

        public RecreateStrategy getRecreateStrategy() {
            return recreateStrategy;
        }

        public void setRecreateStrategy(RecreateStrategy recreateStrategy) {
            this.recreateStrategy = recreateStrategy;
        }
    }

    public static class Recreate {

        /** What happens when a deleted record's unique values are used again. */
        private RecreateStrategy strategy = RecreateStrategy.FREE_UNIQUE;

        /** Separator between the original value and the tombstone timestamp. */
        private String tombstoneSeparator = "~del~";

        public RecreateStrategy getStrategy() {
            return strategy;
        }

        public void setStrategy(RecreateStrategy strategy) {
            this.strategy = strategy;
        }

        public String getTombstoneSeparator() {
            return tombstoneSeparator;
        }

        public void setTombstoneSeparator(String tombstoneSeparator) {
            this.tombstoneSeparator = tombstoneSeparator;
        }
    }

    public static class Purge {

        /** Permanently delete rows that have been in the trash longer than the retention. Off by default. */
        private boolean enabled = false;

        /** How long trashed rows are kept: 90d, 2w, 6M, 1y, ISO-8601 (P1Y6M), or never. */
        private String retention = "365d";

        /** When the purge runs (Spring cron, six fields). */
        private String cron = "0 0 3 * * *";

        /** Time zone for the cron expression and for month/year retention arithmetic. */
        private String zone = "UTC";

        /** Rows read per page. */
        private int batchSize = 500;

        /** Log and count what would be purged without deleting anything. */
        private boolean dryRun = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getRetention() {
            return retention;
        }

        public void setRetention(String retention) {
            this.retention = retention;
        }

        public String getCron() {
            return cron;
        }

        public void setCron(String cron) {
            this.cron = cron;
        }

        public String getZone() {
            return zone;
        }

        public void setZone(String zone) {
            this.zone = zone;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public boolean isDryRun() {
            return dryRun;
        }

        public void setDryRun(boolean dryRun) {
            this.dryRun = dryRun;
        }
    }

    public static class Relations {

        /** Action for associations that declare none. */
        private RelationAction defaultAction = RelationAction.SAFE;

        /**
         * Per-association overrides: {@code actions.<ChildEntity>.<field>=CASCADE}, where the field is
         * the child's association to the parent (or the parent's collection, keyed by the parent entity).
         */
        private Map<String, Map<String, RelationAction>> actions =
                new LinkedHashMap<String, Map<String, RelationAction>>();

        public RelationAction getDefaultAction() {
            return defaultAction;
        }

        public void setDefaultAction(RelationAction defaultAction) {
            this.defaultAction = defaultAction;
        }

        public Map<String, Map<String, RelationAction>> getActions() {
            return actions;
        }

        public void setActions(Map<String, Map<String, RelationAction>> actions) {
            this.actions = actions;
        }
    }

    public static class StartupCheck {

        /** Check at startup that each soft-delete column exists in the database. */
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class Actuator {

        /** Expose the read-only /actuator/softdelete endpoint (when Actuator is present). */
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
