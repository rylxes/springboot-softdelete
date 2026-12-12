package validation.indulge;

import com.github.rylxes.softdelete.SoftDelete;
import com.github.rylxes.softdelete.SoftDeleteRepositoryImpl;
import com.github.rylxes.softdelete.SoftDeleteRestoreConflictException;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** indulge-account-service model on MySQL 8, Boot 3.4 / Hibernate 6.6, with the Boot 3 starter. */
@SpringBootTest
@AutoConfigureMockMvc
class IndulgeScenariosTest {

    static final Instant T0 = Instant.parse("2026-12-12T10:00:00Z");

    @Autowired VirtualAccountRepository accounts;
    @Autowired AccountStatementEntryRepository entries;
    @Autowired SoftDeleteEngine engine;
    @Autowired SoftDeletePurger purger;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    @BeforeEach
    void clean() {
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 0");
        for (String t : jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'indulge'", String.class)) {
            jdbc.execute("TRUNCATE TABLE " + t);
        }
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 1");
        engine.setClock(Clock.fixed(T0, ZoneOffset.UTC));
    }

    @AfterEach
    void reset() {
        engine.setClock(Clock.systemUTC());
    }

    long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    @Test
    void runsOnBoot34_withHibernate6() throws Exception {
        assertThat(SpringBootVersion.getVersion()).startsWith("3.4.");
        assertThat(org.hibernate.Version.getVersionString()).startsWith("6.6");
        assertThat(((Advised) accounts).getTargetSource().getTarget()).isInstanceOf(SoftDeleteRepositoryImpl.class);
    }

    @Test
    void accountNumber_freedOnDelete_derivedDeleteIsSoft() {
        accounts.save(new VirtualAccountEntity("9000000001", "Old Name"));
        accounts.deleteByAccountNumber("9000000001");
        accounts.save(new VirtualAccountEntity("9000000001", "New Name"));

        assertThat(accounts.findByAccountNumber("9000000001")).get().extracting(VirtualAccountEntity::getAccountName).isEqualTo("New Name");
        assertThat(count("SELECT COUNT(*) FROM virtual_accounts WHERE account_number LIKE '9000000001~del~%'")).isEqualTo(1);
        VirtualAccountEntity trashed = accounts.findAllTrashed().get(0);
        assertThatThrownBy(() -> accounts.restore(trashed)).isInstanceOf(SoftDeleteRestoreConflictException.class);
    }

    @Test
    void accountDelete_cascadesToEntries_andRestoreBringsThemBack() {
        VirtualAccountEntity a = accounts.save(new VirtualAccountEntity("9000000002", "A"));
        entries.save(new AccountStatementEntry(a, BigDecimal.TEN));
        entries.save(new AccountStatementEntry(a, BigDecimal.ONE));
        accounts.softDelete(a);

        assertThat(entries.count()).isZero();
        assertThat(SoftDelete.withTrashed(() -> entries.count())).isEqualTo(2);
        accounts.restoreById(a.getId());
        assertThat(entries.count()).isEqualTo(2);
    }

    @Test
    void purge_removesOldAccountWithItsEntries() {
        VirtualAccountEntity a = accounts.save(new VirtualAccountEntity("9000000003", "A"));
        entries.save(new AccountStatementEntry(a, BigDecimal.TEN));
        engine.setClock(Clock.fixed(T0.minus(Duration.ofDays(400)), ZoneOffset.UTC));
        accounts.softDelete(a);
        engine.setClock(Clock.fixed(T0, ZoneOffset.UTC));

        assertThat(purger.purge(VirtualAccountEntity.class).getPurged()).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM virtual_accounts")).isZero();
        assertThat(count("SELECT COUNT(*) FROM account_statement_entries")).isZero();
    }

    @Test
    void actuatorEndpoint() throws Exception {
        accounts.softDelete(accounts.save(new VirtualAccountEntity("9000000004", "A")));
        mvc.perform(get("/actuator/softdelete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entities[?(@.table == 'virtual_accounts')].trashed", hasItem(1)));
    }
}
