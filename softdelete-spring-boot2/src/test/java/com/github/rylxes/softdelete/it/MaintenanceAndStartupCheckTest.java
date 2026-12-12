package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.RecreateStrategy;
import com.github.rylxes.softdelete.SoftDeleteConfigurationException;
import com.github.rylxes.softdelete.support.EntityPolicy;
import com.github.rylxes.softdelete.support.RetentionPeriod;
import com.github.rylxes.softdelete.support.SoftDeleteMaintenance;
import com.github.rylxes.softdelete.support.SoftDeleteRegistry;
import com.github.rylxes.softdelete.support.SoftDeleteStartupChecker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.sql.Timestamp;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MaintenanceAndStartupCheckTest extends AbstractIT {

    @Autowired SoftDeleteMaintenance maintenance;
    @Autowired AccountRepository accounts;
    @Autowired DataSource dataSource;

    @Test
    void tombstoneExistingTrash_freesValuesOfOldTrash() {
        jdbc.update("INSERT INTO account (email, name, deleted_at) VALUES (?, ?, ?)", "old@x.com", "o", Timestamp.from(T0));

        assertThat(maintenance.tombstoneExistingTrash(Account.class, true)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT email FROM account", String.class)).isEqualTo("old@x.com");

        assertThat(maintenance.tombstoneExistingTrash(Account.class, false)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT email FROM account", String.class)).startsWith("old@x.com~del~");
        accounts.save(new Account("old@x.com"));
        assertThat(maintenance.tombstoneExistingTrash(Account.class, false)).isZero();
    }

    @Test
    void startupCheck_failsWhenColumnMissing() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS no_col (id BIGINT PRIMARY KEY)");
        assertThatThrownBy(() -> checker("no_col", "deleted_at").afterSingletonsInstantiated())
                .isInstanceOf(SoftDeleteConfigurationException.class)
                .hasMessageContaining("no_col");
        jdbc.execute("DROP TABLE no_col");
    }

    @Test
    void startupCheck_failsWhenLegacyColumnHoldsDeletedRows() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS legacy_t (id BIGINT PRIMARY KEY, deleted_at TIMESTAMP, removed_at TIMESTAMP)");
        jdbc.update("INSERT INTO legacy_t (id, deleted_at) VALUES (1, ?)", Timestamp.from(T0));
        assertThatThrownBy(() -> checker("legacy_t", "removed_at").afterSingletonsInstantiated())
                .isInstanceOf(SoftDeleteConfigurationException.class)
                .hasMessageContaining("UPDATE legacy_t SET removed_at = deleted_at");

        jdbc.update("UPDATE legacy_t SET removed_at = deleted_at, deleted_at = NULL");
        assertThatCode(() -> checker("legacy_t", "removed_at").afterSingletonsInstantiated()).doesNotThrowAnyException();
        jdbc.execute("DROP TABLE legacy_t");
    }

    @Test
    void startupCheck_passesForTheRealSchema() {
        // the application context started, so the real check passed; a missing table is skipped too
        assertThatCode(() -> checker("not_there", "deleted_at").afterSingletonsInstantiated()).doesNotThrowAnyException();
    }

    private SoftDeleteStartupChecker checker(String table, String column) {
        SoftDeleteRegistry registry = new SoftDeleteRegistry();
        registry.register(new EntityPolicy(TestEntity.class, "X", table, column, true, RetentionPeriod.parse("1y"),
                RecreateStrategy.FREE_UNIQUE, Collections.<Field>emptyList(), Collections.<Field, Integer>emptyMap(), "id"));
        return new SoftDeleteStartupChecker(registry, dataSource);
    }
}
