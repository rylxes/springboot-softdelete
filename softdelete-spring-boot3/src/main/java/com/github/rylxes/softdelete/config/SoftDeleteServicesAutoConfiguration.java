package com.github.rylxes.softdelete.config;

import com.github.rylxes.softdelete.purge.SoftDeletePurgeLock;
import com.github.rylxes.softdelete.purge.SoftDeletePurgeScheduler;
import com.github.rylxes.softdelete.purge.SoftDeletePurger;
import com.github.rylxes.softdelete.relation.SoftDeleteOrphanScanner;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import com.github.rylxes.softdelete.support.SoftDeleteMaintenance;
import com.github.rylxes.softdelete.support.SoftDeleteRegistry;
import com.github.rylxes.softdelete.support.SoftDeleteStartupChecker;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * Services that need a running JPA stack: purge, maintenance, orphan scan, startup
 * check. Skipped when the application has no EntityManagerFactory (e.g. JPA auto-configuration
 * excluded). With several EntityManagerFactories / transaction managers, the primary one (or the beans
 * named {@code entityManagerFactory} / {@code transactionManager}) is used.
 */
@Configuration(proxyBeanMethods = false)
@AutoConfigureAfter({SoftDeleteAutoConfiguration.class, HibernateJpaAutoConfiguration.class})
@ConditionalOnBean({SoftDeleteEngine.class, EntityManagerFactory.class})
public class SoftDeleteServicesAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SoftDeletePurger softDeletePurger(SoftDeleteEngine engine, BeanFactory beans, SoftDeleteProperties properties,
                                             ObjectProvider<SoftDeletePurgeLock> lock,
                                             ApplicationEventPublisher publisher) {
        return new SoftDeletePurger(engine, sharedEntityManager(beans), transactionManager(beans), properties, lock, publisher);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "softdelete.purge", name = "enabled", havingValue = "true")
    public SoftDeletePurgeScheduler softDeletePurgeScheduler(SoftDeletePurger purger, SoftDeleteProperties properties) {
        return new SoftDeletePurgeScheduler(purger, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public SoftDeleteMaintenance softDeleteMaintenance(SoftDeleteEngine engine, BeanFactory beans,
                                                       SoftDeleteProperties properties) {
        return new SoftDeleteMaintenance(engine, sharedEntityManager(beans), transactionManager(beans), properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public SoftDeleteOrphanScanner softDeleteOrphanScanner(SoftDeleteEngine engine, BeanFactory beans) {
        return new SoftDeleteOrphanScanner(engine, sharedEntityManager(beans), transactionManager(beans));
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnProperty(prefix = "softdelete.startup-check", name = "enabled", havingValue = "true", matchIfMissing = true)
    public SoftDeleteStartupChecker softDeleteStartupChecker(SoftDeleteRegistry registry, BeanFactory beans) {
        return new SoftDeleteStartupChecker(registry, primary(beans, DataSource.class, "dataSource"));
    }

    public static EntityManager sharedEntityManager(BeanFactory beans) {
        return SharedEntityManagerCreator.createSharedEntityManager(
                primary(beans, EntityManagerFactory.class, "entityManagerFactory"));
    }

    public static PlatformTransactionManager transactionManager(BeanFactory beans) {
        return primary(beans, PlatformTransactionManager.class, "transactionManager");
    }

    /** The unique or @Primary bean of the type, else the bean with the conventional name. */
    static <T> T primary(BeanFactory beans, Class<T> type, String conventionalName) {
        T bean = beans.getBeanProvider(type).getIfUnique();
        return bean != null ? bean : beans.getBean(conventionalName, type);
    }
}
