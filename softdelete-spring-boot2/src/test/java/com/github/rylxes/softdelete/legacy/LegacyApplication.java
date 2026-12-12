package com.github.rylxes.softdelete.legacy;

import com.github.rylxes.softdelete.SoftDeleteRepositoryFactoryBean;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** A 1.x consumer that still declares the factory bean. */
@SpringBootApplication
@EnableJpaRepositories(repositoryFactoryBeanClass = SoftDeleteRepositoryFactoryBean.class)
public class LegacyApplication {
}
