package com.github.rylxes.softdelete;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Per-entity choice of {@link RecreateStrategy}. Without it the entity uses
 * {@code softdelete.recreate.strategy}; {@code softdelete.tables.<table>.recreate-strategy}
 * overrides both.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SoftDeleteRecreate {

    RecreateStrategy value();
}
