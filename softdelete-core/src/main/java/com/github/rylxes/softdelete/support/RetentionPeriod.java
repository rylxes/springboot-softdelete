package com.github.rylxes.softdelete.support;

import java.time.Duration;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How long trashed rows are kept. Accepts {@code 90d}, {@code 2w}, {@code 6M} (months),
 * {@code 1y}, {@code 12h}, {@code 30m} (minutes), {@code 45s}, ISO-8601 ({@code P1Y6M},
 * {@code PT12H}, {@code P1DT2H}) and {@code never}.
 * <p>
 * Months and years are calendar arithmetic in the given zone, so {@code 6M} back from 12 December
 * is 12 June, not 180 days.
 */
public final class RetentionPeriod {

    private static final Pattern SHORT = Pattern.compile("^(\\d+)\\s*(s|m|h|d|w|M|y)$");

    private final String text;
    private final boolean never;
    private final Period period;
    private final Duration duration;

    private RetentionPeriod(String text, boolean never, Period period, Duration duration) {
        this.text = text;
        this.never = never;
        this.period = period;
        this.duration = duration;
    }

    public static RetentionPeriod parse(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Retention must not be empty; use e.g. 90d, 6M, 1y or never");
        }
        String text = value.trim();
        if ("never".equalsIgnoreCase(text)) {
            return new RetentionPeriod(text, true, Period.ZERO, Duration.ZERO);
        }
        Matcher m = SHORT.matcher(text);
        if (m.matches()) {
            int amount = Integer.parseInt(m.group(1));
            char unit = m.group(2).charAt(0);
            switch (unit) {
                case 's': return new RetentionPeriod(text, false, Period.ZERO, Duration.ofSeconds(amount));
                case 'm': return new RetentionPeriod(text, false, Period.ZERO, Duration.ofMinutes(amount));
                case 'h': return new RetentionPeriod(text, false, Period.ZERO, Duration.ofHours(amount));
                case 'd': return new RetentionPeriod(text, false, Period.ofDays(amount), Duration.ZERO);
                case 'w': return new RetentionPeriod(text, false, Period.ofWeeks(amount), Duration.ZERO);
                case 'M': return new RetentionPeriod(text, false, Period.ofMonths(amount), Duration.ZERO);
                default: return new RetentionPeriod(text, false, Period.ofYears(amount), Duration.ZERO);
            }
        }
        String iso = text.toUpperCase(Locale.ROOT);
        if (iso.startsWith("P")) {
            try {
                int t = iso.indexOf('T');
                Period p = t < 0 ? Period.parse(iso) : (t == 1 ? Period.ZERO : Period.parse(iso.substring(0, t)));
                Duration d = t < 0 ? Duration.ZERO : Duration.parse("P" + iso.substring(t));
                return new RetentionPeriod(text, false, p, d);
            } catch (DateTimeParseException e) {
                // fall through to the error below
            }
        }
        throw new IllegalArgumentException("Invalid retention '" + value
                + "': use e.g. 90d, 2w, 6M, 1y, 12h, P1Y6M or never");
    }

    /** {@code true} for {@code never}: rows are never purged. */
    public boolean isNever() {
        return never;
    }

    /**
     * The instant before which trashed rows are eligible for purge.
     *
     * @throws IllegalStateException for {@code never}
     */
    public Instant cutoff(Instant now, ZoneId zone) {
        if (never) {
            throw new IllegalStateException("Retention 'never' has no cutoff");
        }
        return now.atZone(zone).minus(period).minus(duration).toInstant();
    }

    @Override
    public String toString() {
        return text;
    }
}
