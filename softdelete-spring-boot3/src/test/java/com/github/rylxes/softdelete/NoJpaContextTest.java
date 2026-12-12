package com.github.rylxes.softdelete;

import com.github.rylxes.softdelete.actuator.SoftDeleteActuatorAutoConfiguration;
import com.github.rylxes.softdelete.config.SoftDeleteAutoConfiguration;
import com.github.rylxes.softdelete.config.SoftDeleteServicesAutoConfiguration;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** An application that excludes JPA (like the R2DBC services) still starts with the starter present. */
class NoJpaContextTest {

    @Test
    void contextStartsWithoutEntityManagerFactory() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SoftDeleteAutoConfiguration.class,
                        SoftDeleteServicesAutoConfiguration.class, SoftDeleteActuatorAutoConfiguration.class))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).doesNotHaveBean(SoftDeletePurger.class);
                });
    }
}
