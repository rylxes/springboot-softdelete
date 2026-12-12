package com.github.rylxes.softdelete.support;

import java.util.Locale;

/** Normalises table / entity names for matching {@code softdelete.tables.<key>}. */
public final class TableKeys {

    private TableKeys() {
    }

    /** Lower case with '-', '_', '.' and spaces removed, so AuditLog, audit_log and audit-log match. */
    public static String normalize(String key) {
        if (key == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(key.length());
        for (char c : key.toCharArray()) {
            if (c != '-' && c != '_' && c != '.' && c != ' ' && c != '`' && c != '"') {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }
}
