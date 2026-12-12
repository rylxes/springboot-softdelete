package com.github.rylxes.softdelete.config;

import com.github.rylxes.softdelete.support.SoftDeleteEngine;
import com.github.rylxes.softdelete.support.SoftDeleteIntegrator;
import com.github.rylxes.softdelete.support.SoftDeleteRegistry;
import jakarta.persistence.EntityManager;
import org.hibernate.integrator.spi.Integrator;
import org.hibernate.jpa.boot.spi.IntegratorProvider;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.orm.jpa.AbstractEntityManagerFactoryBean;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Applies soft delete to <b>every</b> EntityManagerFactory in the context — Boot's and any the application
 * builds itself:
 * <ul>
 * <li>adds the {@link SoftDeleteIntegrator} through {@code hibernate.integrator_provider}, keeping any
 * provider the application set;</li>
 * <li>sets the soft-delete filters on each EntityManager when it is created (normally: hide trashed rows),
 * after the application's own entity-manager initializer, if any.</li>
 * </ul>
 */
public class SoftDeleteEntityManagerFactoryPostProcessor implements BeanPostProcessor, BeanFactoryAware {

    static final String INTEGRATOR_PROVIDER = "hibernate.integrator_provider";

    private BeanFactory beanFactory;

    @Override
    public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof AbstractEntityManagerFactoryBean) {
            AbstractEntityManagerFactoryBean emf = (AbstractEntityManagerFactoryBean) bean;
            Map<String, Object> props = emf.getJpaPropertyMap();
            Object existing = props.get(INTEGRATOR_PROVIDER);
            if (!(existing instanceof Provider)) {
                props.put(INTEGRATOR_PROVIDER, new Provider(existing, integrator()));
            }
            Consumer<EntityManager> appInitializer = currentInitializer(emf);
            if (!(appInitializer instanceof ScopeInitializer)) {
                emf.setEntityManagerInitializer(new ScopeInitializer(appInitializer));
            }
        }
        return bean;
    }

    private SoftDeleteIntegrator integrator() {
        final BeanFactory beans = beanFactory;
        return new SoftDeleteIntegrator(
                new Supplier<SoftDeleteProperties>() {
                    @Override
                    public SoftDeleteProperties get() {
                        return beans.getBean(SoftDeleteProperties.class);
                    }
                },
                new Supplier<SoftDeleteRegistry>() {
                    @Override
                    public SoftDeleteRegistry get() {
                        return beans.getBean(SoftDeleteRegistry.class);
                    }
                },
                new Supplier<SoftDeleteEngine>() {
                    @Override
                    public SoftDeleteEngine get() {
                        return beans.getBean(SoftDeleteEngine.class);
                    }
                });
    }

    @SuppressWarnings("unchecked")
    private static Consumer<EntityManager> currentInitializer(AbstractEntityManagerFactoryBean emf) {
        Field field = ReflectionUtils.findField(AbstractEntityManagerFactoryBean.class, "entityManagerInitializer");
        if (field == null) {
            return null;
        }
        ReflectionUtils.makeAccessible(field);
        return (Consumer<EntityManager>) ReflectionUtils.getField(field, emf);
    }

    /** Runs the application's initializer, then sets the soft-delete filters. */
    static final class ScopeInitializer implements Consumer<EntityManager> {
        private final Consumer<EntityManager> appInitializer;

        ScopeInitializer(Consumer<EntityManager> appInitializer) {
            this.appInitializer = appInitializer;
        }

        @Override
        public void accept(EntityManager em) {
            if (appInitializer != null) {
                appInitializer.accept(em);
            }
            SoftDeleteEngine.applyScope(em);
        }
    }

    /** The application's integrators (if any) plus the soft-delete integrator. */
    static final class Provider implements IntegratorProvider {
        private final Object existing;
        private final SoftDeleteIntegrator integrator;

        Provider(Object existing, SoftDeleteIntegrator integrator) {
            this.existing = existing;
            this.integrator = integrator;
        }

        @Override
        public List<Integrator> getIntegrators() {
            List<Integrator> all = new ArrayList<Integrator>();
            if (existing != null) {
                try {
                    Object provider = existing instanceof String
                            ? Class.forName((String) existing).getDeclaredConstructor().newInstance()
                            : existing instanceof Class ? ((Class<?>) existing).getDeclaredConstructor().newInstance() : existing;
                    all.addAll(((IntegratorProvider) provider).getIntegrators());
                } catch (Exception e) {
                    throw new IllegalStateException("Cannot read " + INTEGRATOR_PROVIDER + " " + existing, e);
                }
            }
            all.add(integrator);
            return all;
        }
    }
}
