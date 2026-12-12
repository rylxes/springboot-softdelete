package com.github.rylxes.softdelete.support;

import org.hibernate.mapping.Column;
import org.hibernate.mapping.PersistentClass;
import org.hibernate.mapping.Property;
import org.hibernate.mapping.Value;

import java.util.List;

/**
 * The few Hibernate mapping calls that differ between Hibernate 5.6 (Boot 2) and 6.x (Boot 3).
 * This file is <b>not</b> mirrored verbatim between the two modules.
 */
final class HibernateCompat {

    private HibernateCompat() {
    }

    static List<Column> columns(Value value) {
        return value.getColumns();
    }

    static int length(Column column) {
        Long length = column.getLength();
        return length == null ? 255 : length.intValue();
    }

    /** Properties declared by this entity binding (including those of @MappedSuperclass parents). */
    static List<Property> declaredProperties(PersistentClass pc) {
        return pc.getProperties();
    }
}
