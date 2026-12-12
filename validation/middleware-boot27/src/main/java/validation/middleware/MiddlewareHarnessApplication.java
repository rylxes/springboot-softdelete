package validation.middleware;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.Optional;

/** No soft-delete configuration here: the starter on the classpath is all. */
@SpringBootApplication
@EnableJpaAuditing
public class MiddlewareHarnessApplication {

    /** Like the real app's auditing; the soft-delete library also reads it for deleted_by. */
    @Bean
    public AuditorAware<String> auditorAware() {
        return () -> Optional.of("ops-user");
    }
}
