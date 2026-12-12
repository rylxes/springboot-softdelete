package com.github.rylxes.softdelete.config;

import com.github.rylxes.softdelete.SoftDeleteRepository;
import com.github.rylxes.softdelete.SoftDeleteRepositoryFactoryBean;
import com.github.rylxes.softdelete.SoftDeleteRepositoryImpl;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactoryBean;

/**
 * Makes every repository that extends {@link SoftDeleteRepository} use {@link SoftDeleteRepositoryImpl},
 * so applications need no {@code @EnableJpaRepositories(repositoryFactoryBeanClass = ..)}.
 * Other repositories are left alone.
 */
public class SoftDeleteRepositoryBaseClassPostProcessor implements BeanPostProcessor {

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof JpaRepositoryFactoryBean && !(bean instanceof SoftDeleteRepositoryFactoryBean)) {
            JpaRepositoryFactoryBean<?, ?, ?> factory = (JpaRepositoryFactoryBean<?, ?, ?>) bean;
            Class<?> repositoryInterface = factory.getObjectType();
            if (repositoryInterface != null && SoftDeleteRepository.class.isAssignableFrom(repositoryInterface)) {
                factory.setRepositoryBaseClass(SoftDeleteRepositoryImpl.class);
            }
        }
        return bean;
    }
}
