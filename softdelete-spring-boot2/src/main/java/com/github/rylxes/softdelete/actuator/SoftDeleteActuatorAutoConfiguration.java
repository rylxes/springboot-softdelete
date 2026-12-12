package com.github.rylxes.softdelete.actuator;

import com.github.rylxes.softdelete.config.SoftDeleteServicesAutoConfiguration;
import com.github.rylxes.softdelete.relation.SoftDeleteOrphanScanner;
import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers {@code /actuator/softdelete} when Actuator is on the classpath. */
@Configuration(proxyBeanMethods = false)
@AutoConfigureAfter(SoftDeleteServicesAutoConfiguration.class)
@ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
@ConditionalOnBean(SoftDeleteOrphanScanner.class)
@ConditionalOnProperty(prefix = "softdelete.actuator", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SoftDeleteActuatorAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SoftDeleteEndpoint softDeleteEndpoint(SoftDeleteEngine engine, BeanFactory beans,
                                                 SoftDeleteOrphanScanner orphans) {
        return new SoftDeleteEndpoint(engine, SoftDeleteServicesAutoConfiguration.sharedEntityManager(beans), orphans,
                SoftDeleteServicesAutoConfiguration.transactionManager(beans));
    }
}
