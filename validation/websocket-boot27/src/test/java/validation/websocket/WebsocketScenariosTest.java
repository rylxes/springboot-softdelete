package validation.websocket;

import com.github.rylxes.softdelete.SoftDelete;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** websocket-service + pwbt-websocket-notification models on MySQL 8, Boot 2.7. */
@SpringBootTest(properties = "spring.main.web-application-type=none")
class WebsocketScenariosTest {

    static final Instant T0 = Instant.parse("2026-12-12T10:00:00Z");

    @Autowired PayWithSendTransactionsRepository payWithSend;
    @Autowired PosTransactionsRepository pos;
    @Autowired ClientCredentialsRepository clients;
    @Autowired SoftDeleteEngine engine;
    @Autowired SoftDeletePurger purger;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 0");
        for (String t : jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = 'websocket'", String.class)) {
            jdbc.execute("TRUNCATE TABLE " + t);
        }
        jdbc.execute("SET FOREIGN_KEY_CHECKS = 1");
        engine.setClock(Clock.fixed(T0, ZoneOffset.UTC));
    }

    @AfterEach
    void reset() {
        engine.setClock(Clock.systemUTC());
    }

    @Test
    void payWithSend_softDelete_hiddenFromDerivedQuery_visibleInOnlyTrashed() {
        PayWithSendTransactions a = payWithSend.save(new PayWithSendTransactions("TX1", "2032ONPN", BigDecimal.TEN));
        payWithSend.save(new PayWithSendTransactions("TX2", "2032ONPN", BigDecimal.ONE));
        payWithSend.deleteById(a.getId());

        assertThat(payWithSend.findByTerminalId("2032ONPN")).extracting(PayWithSendTransactions::getTxnId).containsExactly("TX2");
        assertThat(SoftDelete.onlyTrashed(() -> payWithSend.findByTerminalId("2032ONPN")))
                .extracting(PayWithSendTransactions::getTxnId).containsExactly("TX1");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pay_with_send_txns", Long.class)).isEqualTo(2);
    }

    @Test
    void posTransaction_uniqueIdReusedAfterDelete_andRestoreRefusedWhileTaken() {
        PosTransactions old = pos.save(new PosTransactions("UID-1", "2032ONPN"));
        pos.delete(old);
        pos.save(new PosTransactions("UID-1", "2032ONPN"));

        assertThat(pos.findByUniqueId("UID-1")).isPresent();
        assertThat(pos.countWithTrashed()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> pos.restoreById(old.getId()))
                .isInstanceOf(com.github.rylxes.softdelete.SoftDeleteRestoreConflictException.class);
    }

    @Test
    void clientCredentials_ownIdEntity_batchDelete_andRecreate() {
        ClientCredentials a = clients.save(new ClientCredentials("client-a"));
        ClientCredentials b = clients.save(new ClientCredentials("client-b"));
        clients.deleteAllInBatch(Arrays.asList(a, b));

        assertThat(clients.findByClientIdAndActiveTrue("client-a")).isEmpty();
        clients.save(new ClientCredentials("client-a"));
        assertThat(clients.findByClientIdAndActiveTrue("client-a")).isPresent();
        assertThat(clients.countTrashed()).isEqualTo(2);
    }

    @Test
    void purge_30dRetention_inBatchesOfTwo() {
        for (int i = 0; i < 5; i++) {
            PayWithSendTransactions t = payWithSend.save(new PayWithSendTransactions("OLD" + i, "T", BigDecimal.ONE));
            engine.setClock(Clock.fixed(T0.minus(Duration.ofDays(31)), ZoneOffset.UTC));
            payWithSend.softDelete(t);
            engine.setClock(Clock.fixed(T0, ZoneOffset.UTC));
        }
        PayWithSendTransactions recent = payWithSend.save(new PayWithSendTransactions("NEW", "T", BigDecimal.ONE));
        engine.setClock(Clock.fixed(T0.minus(Duration.ofDays(29)), ZoneOffset.UTC));
        payWithSend.softDelete(recent);
        engine.setClock(Clock.fixed(T0, ZoneOffset.UTC));

        assertThat(purger.purge(PayWithSendTransactions.class).getPurged()).isEqualTo(5);
        assertThat(jdbc.queryForList("SELECT txn_id FROM pay_with_send_txns", String.class)).containsExactly("NEW");
    }
}
