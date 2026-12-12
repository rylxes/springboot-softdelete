package validation.notification;

import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/** An app that excludes JPA (like notification) still starts with the starter on the classpath. */
@SpringBootTest(classes = NotificationLikeApplication.class, properties = "spring.main.web-application-type=none")
class NotificationLikeAppTest {

    @Autowired ApplicationContext context;

    @Test
    void startsWithoutJpa_andRegistersNoJpaServices() {
        assertThat(context.getBeanProvider(SoftDeletePurger.class).getIfAvailable()).isNull();
        assertThat(context.getBeanProvider(SoftDeleteEngine.class).getIfAvailable()).isNotNull();
    }
}
