package com.github.rylxes.softdelete.config;

import com.github.rylxes.softdelete.SoftDeleteActorProvider;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import com.github.rylxes.softdelete.support.DefaultSoftDeleteActorProvider;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import com.github.rylxes.softdelete.support.SoftDeleteRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


/**
 * Wires soft delete into a Spring Boot JPA application with no other configuration.
 * <p>
 * Plain {@code @Configuration} with {@code @AutoConfigureBefore} (not {@code @AutoConfiguration}) so
 * the same class works from Boot 2.6 upwards.
 */
@Configuration(proxyBeanMethods = false)
@AutoConfigureBefore(HibernateJpaAutoConfiguration.class)
@ConditionalOnClass(name = {"jakarta.persistence.EntityManager", "org.hibernate.Session",
        "org.springframework.data.jpa.repository.support.JpaRepositoryFactoryBean"})
@EnableConfigurationProperties(SoftDeleteProperties.class)
public class SoftDeleteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SoftDeleteRegistry softDeleteRegistry() {
        return new SoftDeleteRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public SoftDeleteEngine softDeleteEngine(SoftDeleteRegistry registry, SoftDeleteProperties properties,
                                             ObjectProvider<SoftDeleteActorProvider> actorProvider,
                                             ApplicationEventPublisher publisher,
                                             ObjectProvider<SoftDeletePurger> purger) {
        return new SoftDeleteEngine(registry, properties, actorProvider, publisher, purger);
    }

    @Bean
    @ConditionalOnMissingBean
    public SoftDeleteActorProvider softDeleteActorProvider(
            ObjectProvider<org.springframework.data.domain.AuditorAware<?>> auditorAware) {
        return new DefaultSoftDeleteActorProvider(auditorAware);
    }

    @Bean
    public static SoftDeleteRepositoryBaseClassPostProcessor softDeleteRepositoryBaseClassPostProcessor() {
        return new SoftDeleteRepositoryBaseClassPostProcessor();
    }

    @Bean
    public static SoftDeleteEntityManagerFactoryPostProcessor softDeleteEntityManagerFactoryPostProcessor() {
        return new SoftDeleteEntityManagerFactoryPostProcessor();
    }
}
