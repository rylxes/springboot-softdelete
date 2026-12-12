package com.github.rylxes.softdelete.support;

import com.github.rylxes.softdelete.RelationAction;

import java.lang.reflect.Field;

/**
 * One parent → children association in which at least one side is soft-deletable, with the action
 * resolved from {@code @OnSoftDelete}, properties or the default.
 * <p>
 * The children are reached through {@code childField} (the child's {@code @ManyToOne}) when the
 * child maps the association, otherwise through {@code parentField} (the parent's collection).
 */
public final class RelationPolicy {

    private final Class<?> parentType;
    private final Class<?> childType;
    private final String childEntityName;
    private final String parentEntityName;
    private final String childAttribute;
    private final String parentAttribute;
    private final Field childField;
    private final Field parentField;
    private final RelationAction action;
    private final boolean declared;
    private final String childTable;
    private final String fkColumn;
    private final String parentTable;
    private final String parentPkColumn;

    public RelationPolicy(Class<?> parentType, String parentEntityName, Class<?> childType, String childEntityName,
                          String childAttribute, String parentAttribute, Field childField, Field parentField,
                          RelationAction action, boolean declared, String childTable, String fkColumn,
                          String parentTable, String parentPkColumn) {
        this.parentType = parentType;
        this.parentEntityName = parentEntityName;
        this.childType = childType;
        this.childEntityName = childEntityName;
        this.childAttribute = childAttribute;
        this.parentAttribute = parentAttribute;
        this.childField = childField;
        this.parentField = parentField;
        this.action = action;
        this.declared = declared;
        this.childTable = childTable;
        this.fkColumn = fkColumn;
        this.parentTable = parentTable;
        this.parentPkColumn = parentPkColumn;
    }

    public Class<?> getParentType() {
        return parentType;
    }

    public Class<?> getChildType() {
        return childType;
    }

    public String getChildEntityName() {
        return childEntityName;
    }

    public String getParentEntityName() {
        return parentEntityName;
    }

    /** The child's association attribute to the parent, or {@code null} for a unidirectional parent collection. */
    public String getChildAttribute() {
        return childAttribute;
    }

    /** The parent's collection attribute, or {@code null} when the parent maps none. */
    public String getParentAttribute() {
        return parentAttribute;
    }

    /** Reflective field behind {@link #getChildAttribute()}, or {@code null} (property access). */
    public Field getChildField() {
        return childField;
    }

    /** Reflective field behind {@link #getParentAttribute()}, or {@code null}. */
    public Field getParentField() {
        return parentField;
    }

    /** Never {@link RelationAction#DEFAULT}. */
    public RelationAction getAction() {
        return action;
    }

    /** Whether the action came from an annotation or property rather than the default. */
    public boolean isDeclared() {
        return declared;
    }

    public String getChildTable() {
        return childTable;
    }

    /** FK column in the child table, or {@code null} when not known. */
    public String getFkColumn() {
        return fkColumn;
    }

    public String getParentTable() {
        return parentTable;
    }

    public String getParentPkColumn() {
        return parentPkColumn;
    }

    /** Readable name, e.g. {@code MerchantTerminal.merchantDetail -> MerchantDetail}. */
    public String describe() {
        String via = childAttribute != null ? childAttribute : "(" + parentType.getSimpleName() + "." + parentAttribute + ")";
        return childType.getSimpleName() + "." + via + " -> " + parentType.getSimpleName();
    }

    @Override
    public String toString() {
        return describe() + " [" + action + "]";
    }
}
