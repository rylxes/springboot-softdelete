package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.SoftDeleteActorProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.AuditorAware;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Uses Spring Data's {@link AuditorAware} bean if there is one, otherwise the Spring Security
 * principal name if Spring Security is on the classpath, otherwise {@code null}.
 */
public class DefaultSoftDeleteActorProvider implements SoftDeleteActorProvider {

    private static final String SECURITY_HOLDER = "org.springframework.security.core.context.SecurityContextHolder";

    private final ObjectProvider<AuditorAware<?>> auditorAware;

    public DefaultSoftDeleteActorProvider(ObjectProvider<AuditorAware<?>> auditorAware) {
        this.auditorAware = auditorAware;
    }

    @Override
    public String currentActor() {
        AuditorAware<?> auditor = auditorAware.getIfUnique();
        if (auditor != null) {
            Optional<?> current = auditor.getCurrentAuditor();
            if (current != null && current.isPresent()) {
                return String.valueOf(current.get());
            }
        }
        return securityPrincipal();
    }

    private static String securityPrincipal() {
        try {
            Class<?> holder = Class.forName(SECURITY_HOLDER, false, DefaultSoftDeleteActorProvider.class.getClassLoader());
            Object context = holder.getMethod("getContext").invoke(null);
            Object auth = context.getClass().getMethod("getAuthentication").invoke(context);
            if (auth == null) {
                return null;
            }
            Method isAuthenticated = auth.getClass().getMethod("isAuthenticated");
            if (!Boolean.TRUE.equals(isAuthenticated.invoke(auth))) {
                return null;
            }
            Object name = auth.getClass().getMethod("getName").invoke(auth);
            return name == null ? null : name.toString();
        } catch (ClassNotFoundException e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }
}
