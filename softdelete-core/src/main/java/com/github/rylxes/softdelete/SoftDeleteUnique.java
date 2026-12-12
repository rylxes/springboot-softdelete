package com.github.rylxes.softdelete;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field that must be unique among <b>active</b> rows (an email, a terminal serial,
 * a merchant code). Several marked fields on one entity form a composite key.
 * <p>
 * What happens to these fields when a row is soft-deleted and the same value is created again
 * is set by {@link SoftDeleteRecreate}.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SoftDeleteUnique {
}
