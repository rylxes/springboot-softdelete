package validation.coralpay;

import com.github.rylxes.softdelete.SoftDeleteRepositoryImpl;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** coralpay-proxy model on MySQL 8, Boot 2.6.4 (auto-configuration from spring.factories). */
@SpringBootTest(properties = "spring.main.web-application-type=none")
class CoralpayScenariosTest {

    @Autowired HostConfigurationRepository hosts;
    @Autowired SoftDeleteEngine engine;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.execute("TRUNCATE TABLE host_configuration");
    }

    @Test
    void runsOnBoot26_withSoftDeleteRepositoryAsBaseClass() throws Exception {
        assertThat(SpringBootVersion.getVersion()).startsWith("2.6.");
        assertThat(org.hibernate.Version.getVersionString()).startsWith("5.");
        Object target = ((Advised) hosts).getTargetSource().getTarget();
        assertThat(target).isInstanceOf(SoftDeleteRepositoryImpl.class);
    }

    @Test
    void hostConfig_replacedForTheSameTerminal_oldOneKeptInTrash() {
        HostConfiguration old = hosts.save(new HostConfiguration("2CRP0001", "10.0.0.1", "5003"));
        hosts.delete(old);
        hosts.save(new HostConfiguration("2CRP0001", "10.0.0.2", "5003"));

        assertThat(hosts.findByTerminalId("2CRP0001")).get().extracting(HostConfiguration::getIpAddress).isEqualTo("10.0.0.2");
        assertThat(hosts.findAllTrashed()).extracting(HostConfiguration::getIpAddress).containsExactly("10.0.0.1");
        assertThat(hosts.countWithTrashed()).isEqualTo(2);
    }

    @Test
    void restoreAfterNewConfigIsDeleted() {
        HostConfiguration old = hosts.save(new HostConfiguration("2CRP0002", "10.0.0.1", "5003"));
        hosts.delete(old);
        HostConfiguration replacement = hosts.save(new HostConfiguration("2CRP0002", "10.0.0.9", "5003"));
        hosts.forceDelete(replacement);
        hosts.restoreById(old.getId());

        assertThat(hosts.findByTerminalId("2CRP0002")).get().extracting(HostConfiguration::getIpAddress).isEqualTo("10.0.0.1");
        assertThat(hosts.countWithTrashed()).isEqualTo(1);
    }
}
