package validation.middleware;

import com.github.rylxes.softdelete.SoftDelete;
import com.github.rylxes.softdelete.SoftDeleteConfigurationException;
import com.github.rylxes.softdelete.SoftDeleteRestoreConflictException;
import com.github.rylxes.softdelete.purge.PurgeResult;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import javax.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** middleware domain on MySQL 8, Boot 2.7 / Hibernate 5.6, with the Boot 2 starter. */
@SpringBootTest
@AutoConfigureMockMvc
class MiddlewareScenariosTest {

    static final Instant T0 = Instant.parse("2026-12-12T10:00:00Z");

    @Autowired MerchantDetailRepository merchants;
    @Autowired MerchantTerminalRepository terminals;
    @Autowired MerchantTerminalCurrencyLimitRepository limits;
    @Autowired PwbtSourceRepository pwbtSources;
    @Autowired UnmatchedPwbtTransactionRepository unmatched;
    @Autowired SoftDeleteEngine engine;
    @Autowired SoftDeletePurger purger;
    @Autowired SoftDeleteProperties properties;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired EntityManager em;
    @Autowired MockMvc mvc;

    @BeforeEach
    void clean() {
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 0");
        for (String t : jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'middleware'", String.class)) {
            jdbc.execute("TRUNCATE TABLE " + t);
        }
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 1");
        at(T0);
    }

    @AfterEach
    void reset() {
        engine.setClock(Clock.systemUTC());
        properties.getPurge().setDryRun(false);
    }

    void at(Instant i) {
        engine.setClock(Clock.fixed(i, ZoneOffset.UTC));
    }

    long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    MerchantDetail merchantWithTerminal(String mid, String serial) {
        MerchantDetail m = merchants.save(new MerchantDetail(mid, "Biz " + mid));
        MerchantTerminal t = terminals.save(new MerchantTerminal(m, "2032" + serial, serial));
        limits.save(new MerchantTerminalCurrencyLimit(t, "NGN", new BigDecimal("500000"), new BigDecimal("5000000")));
        return m;
    }

    @Test
    void terminal_deleteAndRecreateSameSerial_onMySqlUniqueIndex() {
        MerchantDetail m = merchants.save(new MerchantDetail("M1", "Biz"));
        MerchantTerminal old = terminals.save(new MerchantTerminal(m, "2032ONPN", "SN-0001"));
        terminals.delete(old);

        MerchantTerminal again = terminals.save(new MerchantTerminal(m, "2032ONPN", "SN-0001"));

        assertThat(again.getId()).isNotEqualTo(old.getId());
        assertThat(jdbc.queryForObject("SELECT terminal_serial_number FROM merchant_terminals WHERE id = ?", String.class, old.getId()))
                .startsWith("SN-0001~del~");
        assertThat(terminals.findByNibbsTerminalId("2032ONPN")).extracting(MerchantTerminal::getId).containsExactly(again.getId());
    }

    @Test
    void derivedQueryOutsideTransaction_excludesTrashed_withTrashedScopeIncludesIt() {
        MerchantDetail m = merchants.save(new MerchantDetail("M1", "Biz"));
        MerchantTerminal t = terminals.save(new MerchantTerminal(m, "2032ABCD", "SN-1"));
        terminals.softDelete(t);

        assertThat(terminals.findByNibbsTerminalId("2032ABCD")).isEmpty();
        assertThat(SoftDelete.withTrashed(() -> terminals.findByNibbsTerminalId("2032ABCD"))).hasSize(1);
        assertThat(merchants.findByMerchantId("M1")).isPresent();
    }

    @Test
    void merchantDelete_cascadesToTerminalsAndLimits_andRestoreBringsAllBack() {
        MerchantDetail m = merchantWithTerminal("M1", "SN-1");
        merchants.softDelete(m);

        assertThat(count("SELECT COUNT(*) FROM merchant_terminals WHERE deleted_at IS NOT NULL")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM merchant_terminal_currency_limits WHERE deleted_at IS NOT NULL")).isEqualTo(1);
        assertThat(count("SELECT COUNT(DISTINCT deleted_at) FROM (SELECT deleted_at FROM merchant_detail UNION ALL "
                + "SELECT deleted_at FROM merchant_terminals UNION ALL SELECT deleted_at FROM merchant_terminal_currency_limits) x")).isEqualTo(1);

        merchants.restoreById(m.getId());
        assertThat(count("SELECT COUNT(*) FROM merchant_terminals WHERE deleted_at IS NULL")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM merchant_terminal_currency_limits WHERE deleted_at IS NULL")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT merchant_id FROM merchant_detail", String.class)).isEqualTo("M1");
    }

    @Test
    void entityManagerRemove_withJpaCascadeAll_softDeletesWholeTree() {
        MerchantDetail m = merchantWithTerminal("M1", "SN-1");
        tx.executeWithoutResult(s -> em.remove(em.find(MerchantDetail.class, m.getId())));

        assertThat(count("SELECT COUNT(*) FROM merchant_detail")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM merchant_detail WHERE deleted_at IS NOT NULL")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM merchant_terminals WHERE deleted_at IS NOT NULL")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM merchant_terminal_currency_limits WHERE deleted_at IS NOT NULL")).isEqualTo(1);
    }

    @Test
    void currencyLimit_compositeKey_revivesTrashedRow() {
        MerchantDetail m = merchants.save(new MerchantDetail("M1", "Biz"));
        MerchantTerminal t = terminals.save(new MerchantTerminal(m, "2032ONPN", "SN-1"));
        MerchantTerminalCurrencyLimit old = limits.save(new MerchantTerminalCurrencyLimit(t, "NGN", new BigDecimal("1000"), new BigDecimal("10000")));
        limits.delete(old);

        MerchantTerminalCurrencyLimit fresh = limits.save(new MerchantTerminalCurrencyLimit(t, "NGN", new BigDecimal("500000000"), new BigDecimal("900000000")));

        assertThat(fresh.getId()).isEqualTo(old.getId());
        assertThat(count("SELECT COUNT(*) FROM merchant_terminal_currency_limits")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT transaction_amount_limit FROM merchant_terminal_currency_limits", BigDecimal.class))
                .isEqualByComparingTo("500000000");
        assertThat(count("SELECT version FROM merchant_terminal_currency_limits")).isGreaterThan(old.getVersion());
        assertThat(jdbc.queryForObject("SELECT deleted_at FROM merchant_terminal_currency_limits", Object.class)).isNull();
    }

    @Test
    void restore_conflictOnMerchantId_isRefused() {
        MerchantDetail old = merchants.save(new MerchantDetail("M9", "Old"));
        merchants.delete(old);
        merchants.save(new MerchantDetail("M9", "New"));

        assertThatThrownBy(() -> merchants.restoreById(old.getId())).isInstanceOf(SoftDeleteRestoreConflictException.class);
    }

    @Test
    void deletedBy_comesFromTheAppsAuditorAware() {
        MerchantDetail m = merchants.save(new MerchantDetail("M1", "Biz"));
        merchants.softDelete(m);
        assertThat(jdbc.queryForObject("SELECT deleted_by FROM merchant_detail", String.class)).isEqualTo("ops-user");
    }

    @Test
    void switchedOffPwbtSource_isHardDeleted_andTrashedMerchantsGoWithIt() {
        PwbtSource unused = pwbtSources.save(new PwbtSource("UNUSED"));
        pwbtSources.delete(unused);
        assertThat(count("SELECT COUNT(*) FROM pwbt_source")).isZero();

        PwbtSource used = pwbtSources.save(new PwbtSource("F4B"));
        MerchantDetail active = new MerchantDetail("M1", "Biz");
        active.setPwbtSource(used);
        merchants.save(active);
        assertThatThrownBy(() -> pwbtSources.delete(used)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(count("SELECT COUNT(*) FROM merchant_detail")).isEqualTo(1);

        merchants.softDelete(merchants.findByMerchantId("M1").get());
        pwbtSources.delete(pwbtSources.findById(used.getId()).get());
        assertThat(count("SELECT COUNT(*) FROM pwbt_source")).isZero();
        assertThat(count("SELECT COUNT(*) FROM merchant_detail")).isZero();
    }

    @Test
    void purge_usesPerTableRetention_andRemovesWholeTrashedTree() {
        UnmatchedPwbtTransaction old = unmatched.save(new UnmatchedPwbtTransaction("FLW-OLD", "2032ONPN"));
        UnmatchedPwbtTransaction recent = unmatched.save(new UnmatchedPwbtTransaction("FLW-NEW", "2032ONPN"));
        MerchantDetail m = merchantWithTerminal("M1", "SN-1");
        at(T0.minus(Duration.ofDays(100)));
        unmatched.softDelete(old);
        at(T0.minus(Duration.ofDays(400)));
        merchants.softDelete(m);
        at(T0.minus(Duration.ofDays(10)));
        unmatched.softDelete(recent);
        at(T0);

        properties.getPurge().setDryRun(true);
        assertThat(purger.purge(UnmatchedPwbtTransaction.class).getPurged()).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM unmatched_pwbt_transaction")).isEqualTo(2);
        properties.getPurge().setDryRun(false);

        List<PurgeResult> results = purger.purgeAll();

        assertThat(results).allMatch(r -> r.getFailed() == 0 && r.getPostponed() == 0);
        assertThat(jdbc.queryForList("SELECT flw_ref FROM unmatched_pwbt_transaction", String.class)).containsExactly("FLW-NEW");
        assertThat(count("SELECT COUNT(*) FROM merchant_detail")).isZero();
        assertThat(count("SELECT COUNT(*) FROM merchant_terminals")).isZero();
        assertThat(count("SELECT COUNT(*) FROM merchant_terminal_currency_limits")).isZero();
    }

    @Test
    void actuatorEndpoint_reportsTheMiddlewareTables() throws Exception {
        merchants.softDelete(merchantWithTerminal("M1", "SN-1"));

        mvc.perform(get("/actuator/softdelete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entities[?(@.table == 'merchant_detail')].trashed", hasItem(1)))
                .andExpect(jsonPath("$.entities[?(@.table == 'pwbt_source')].enabled", hasItem(false)))
                .andExpect(jsonPath("$.entities[?(@.table == 'unmatched_pwbt_transaction')].retention", hasItem("90d")))
                .andExpect(jsonPath("$.entities[?(@.table == 'merchant_terminal_currency_limits')].recreateStrategy", hasItem("REVIVE")))
                .andExpect(jsonPath("$.relations[?(@.relation == 'MerchantTerminal.mMerchantDetail -> MerchantDetail')].action", hasItem("SAFE")));
    }

    @Test
    void startupCheck_onMySql_refusesATableWithoutTheColumn() {
        jdbc.execute("DROP TABLE IF EXISTS middleware_check.merchant_detail");
        jdbc.execute("CREATE TABLE middleware_check.merchant_detail (id BIGINT PRIMARY KEY AUTO_INCREMENT, merchant_id VARCHAR(255))");

        assertThatThrownBy(() -> new SpringApplicationBuilder(MiddlewareHarnessApplication.class)
                .run("--spring.datasource.url=jdbc:mysql://localhost:33071/middleware_check",
                        "--spring.jpa.hibernate.ddl-auto=none", "--server.port=0", "--spring.jmx.enabled=false").close())
                .isInstanceOf(SoftDeleteConfigurationException.class)
                .hasMessageContaining("Table merchant_detail has no column 'deleted_at'");
    }
}
