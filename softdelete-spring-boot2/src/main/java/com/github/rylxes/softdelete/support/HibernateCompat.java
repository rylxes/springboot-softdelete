package com.github.rylxes.softdelete.support;

import org.hibernate.mapping.Column;
import org.hibernate.mapping.PersistentClass;
import org.hibernate.mapping.Property;
import org.hibernate.mapping.Selectable;
import org.hibernate.mapping.Value;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The few Hibernate mapping calls that differ between Hibernate 5.6 (Boot 2) and 6.x (Boot 3).
 * This file is <b>not</b> mirrored verbatim between the two modules.
 */
final class HibernateCompat {

    private HibernateCompat() {
    }

    static List<Column> columns(Value value) {
        List<Column> columns = new ArrayList<Column>();
        Iterator<Selectable> it = value.getColumnIterator();
        while (it.hasNext()) {
            Selectable s = it.next();
            if (s instanceof Column) {
                columns.add((Column) s);
            }
        }
        return columns;
    }

    static int length(Column column) {
        return column.getLength();
    }

    /** Properties declared by this entity binding (including those of @MappedSuperclass parents). */
    @SuppressWarnings("unchecked")
    static List<Property> declaredProperties(PersistentClass pc) {
        List<Property> properties = new ArrayList<Property>();
        Iterator<Property> it = pc.getPropertyIterator();
        while (it.hasNext()) {
            properties.add(it.next());
        }
        return properties;
    }
}
