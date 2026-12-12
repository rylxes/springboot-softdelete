package com.github.rylxes.softdelete.customemf;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import jakarta.persistence.EntityManagerFactory;
import javax.sql.DataSource;
import java.util.concurrent.atomic.AtomicInteger;

/** An app that builds its own EntityManagerFactory (no Boot JPA auto-configuration, no customizers). */
@SpringBootApplication(exclude = HibernateJpaAutoConfiguration.class)
@EnableJpaRepositories
public class CustomEmfApplication {

    /** Counts calls of the app's own entity-manager initializer. */
    public static final AtomicInteger APP_INITIALIZER_CALLS = new AtomicInteger();

    @Bean
    public DataSource dataSource() {
        return DataSourceBuilder.create().url("jdbc:h2:mem:customemf;DB_CLOSE_DELAY=-1").username("sa").build();
    }

    @Bean
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
        emf.setDataSource(dataSource);
        emf.setPackagesToScan(CustomEmfApplication.class.getPackage().getName());
        emf.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        emf.getJpaPropertyMap().put("hibernate.hbm2ddl.auto", "create-drop");
        emf.setEntityManagerInitializer(em -> APP_INITIALIZER_CALLS.incrementAndGet());
        return emf;
    }

    @Bean
    public JpaTransactionManager transactionManager(EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }
}
