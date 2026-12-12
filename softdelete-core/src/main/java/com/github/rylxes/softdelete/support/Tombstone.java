package com.github.rylxes.softdelete.support;

import java.time.Instant;

/**
 * Appends and removes the suffix that frees a unique value when its row is soft-deleted:
 * {@code ada@x.com} becomes {@code ada@x.com~del~<epoch millis in base 36>}.
 */
public final class Tombstone {

    private Tombstone() {
    }

    public static String apply(String value, Instant at, String separator) {
        return value + suffix(at, separator);
    }

    public static String suffix(Instant at, String separator) {
        return separator + Long.toString(at.toEpochMilli(), 36);
    }

    /** {@code true} if the value ends with a tombstone suffix made with this separator. */
    public static boolean isTombstoned(String value, String separator) {
        return suffixStart(value, separator) >= 0;
    }

    /** The original value, or the value unchanged if it carries no tombstone. */
    public static String strip(String value, String separator) {
        int start = suffixStart(value, separator);
        return start < 0 ? value : value.substring(0, start);
    }

    private static int suffixStart(String value, String separator) {
        if (value == null || separator == null || separator.isEmpty()) {
            return -1;
        }
        int idx = value.lastIndexOf(separator);
        if (idx < 0) {
            return -1;
        }
        String tail = value.substring(idx + separator.length());
        if (tail.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < tail.length(); i++) {
            char c = tail.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z'))) {
                return -1;
            }
        }
        return idx;
    }
}
