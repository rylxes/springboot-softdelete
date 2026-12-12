package validation.notification;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Same exclusions as notification's NotificationApplication (it runs on R2DBC). */
@SpringBootApplication(exclude = {
        org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration.class,
        org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration.class
})
public class NotificationLikeApplication {
}
