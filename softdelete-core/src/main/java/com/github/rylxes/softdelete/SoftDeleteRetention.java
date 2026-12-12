package com.github.rylxes.softdelete;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * How long soft-deleted rows of this entity are kept before the purge removes them, e.g.
 * {@code "90d"}, {@code "6M"}, {@code "1y"}, {@code "P1Y6M"}, or {@code "never"}.
 * Overrides {@code softdelete.purge.retention}; {@code softdelete.tables.<table>.retention}
 * overrides this.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SoftDeleteRetention {

    String value();
}
