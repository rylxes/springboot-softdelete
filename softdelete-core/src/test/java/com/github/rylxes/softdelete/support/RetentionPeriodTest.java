package com.github.rylxes.softdelete.support;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RetentionPeriodTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    private static Instant cutoff(String text) {
        return RetentionPeriod.parse(text).cutoff(NOW, ZoneOffset.UTC);
    }

    @Test
    void shortForms() {
        assertThat(cutoff("90d")).isEqualTo(Instant.parse("2026-09-13T00:00:00Z"));
        assertThat(cutoff("2w")).isEqualTo(Instant.parse("2026-11-28T00:00:00Z"));
        assertThat(cutoff("6M")).isEqualTo(Instant.parse("2026-06-12T00:00:00Z"));
        assertThat(cutoff("1y")).isEqualTo(Instant.parse("2025-12-12T00:00:00Z"));
        assertThat(cutoff("12h")).isEqualTo(Instant.parse("2026-12-11T12:00:00Z"));
        assertThat(cutoff("30m")).isEqualTo(Instant.parse("2026-12-11T23:30:00Z"));
        assertThat(cutoff("45s")).isEqualTo(Instant.parse("2026-12-11T23:59:15Z"));
    }

    @Test
    void isoForms() {
        assertThat(cutoff("P1Y6M")).isEqualTo(Instant.parse("2025-06-12T00:00:00Z"));
        assertThat(cutoff("PT12H")).isEqualTo(Instant.parse("2026-12-11T12:00:00Z"));
        assertThat(cutoff("P1DT2H")).isEqualTo(Instant.parse("2026-12-10T22:00:00Z"));
    }

    @Test
    void never() {
        RetentionPeriod never = RetentionPeriod.parse("never");
        assertThat(never.isNever()).isTrue();
        assertThatThrownBy(() -> never.cutoff(NOW, ZoneOffset.UTC)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void invalidValueNamesIt() {
        assertThatThrownBy(() -> RetentionPeriod.parse("abc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'abc'");
        assertThatThrownBy(() -> RetentionPeriod.parse(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
