package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Supplier;

@SpringBootTest(classes = TestApplication.class)
public abstract class AbstractIT {

    protected static final Instant T0 = Instant.parse("2026-12-12T10:00:00Z");

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected TransactionTemplate tx;
    @Autowired protected EntityManager em;
    @Autowired protected SoftDeleteEngine engine;
    @Autowired protected SoftDeleteProperties properties;
    @Autowired protected TestApplication.EventRecorder recorder;
    @Autowired protected TestApplication.TogglePurgeLock purgeLock;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        List<String> tables = jdbc.queryForList(
                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC'", String.class);
        for (String t : tables) {
            jdbc.execute("TRUNCATE TABLE \"" + t + "\"");
        }
        jdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
        at(T0);
        recorder.events.clear();
        purgeLock.available = true;
    }

    @AfterEach
    void resetClock() {
        engine.setClock(Clock.systemUTC());
        properties.getPurge().setDryRun(false);
        properties.getPurge().setBatchSize(500);
    }

    /** Sets the library clock. */
    protected void at(Instant instant) {
        engine.setClock(Clock.fixed(instant, ZoneOffset.UTC));
    }

    protected <T> T inTx(Supplier<T> action) {
        return tx.execute(s -> action.get());
    }

    protected void inTx(Runnable action) {
        tx.executeWithoutResult(s -> action.run());
    }

    /** Rows in a table regardless of soft-delete state. */
    protected long rows(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    protected long trashedRows(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE deleted_at IS NOT NULL", Long.class);
    }
}
