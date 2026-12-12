package com.github.rylxes.softdelete;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares what deleting the parent does to the children of an association. Put it on either side:
 * the child's {@code @ManyToOne}/{@code @OneToOne} field, or the parent's {@code @OneToMany} field.
 * {@code softdelete.relations.actions.<ChildEntity>.<field>} overrides it.
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OnSoftDelete {

    RelationAction value() default RelationAction.DEFAULT;
}
