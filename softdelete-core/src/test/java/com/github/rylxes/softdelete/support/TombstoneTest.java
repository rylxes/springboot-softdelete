package com.github.rylxes.softdelete.support;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TombstoneTest {

    private static final Instant AT = Instant.ofEpochMilli(1702000000000L);
    private static final String SEP = "~del~";

    @Test
    void appliesBase36MillisSuffix() {
        assertThat(Tombstone.apply("ada@x.com", AT, SEP))
                .isEqualTo("ada@x.com~del~" + Long.toString(1702000000000L, 36));
    }

    @Test
    void stripRoundTrips() {
        String t = Tombstone.apply("ada@x.com", AT, SEP);
        assertThat(Tombstone.isTombstoned(t, SEP)).isTrue();
        assertThat(Tombstone.strip(t, SEP)).isEqualTo("ada@x.com");
    }

    @Test
    void stripLeavesPlainValueAlone() {
        assertThat(Tombstone.isTombstoned("ada@x.com", SEP)).isFalse();
        assertThat(Tombstone.strip("ada@x.com", SEP)).isEqualTo("ada@x.com");
    }

    @Test
    void separatorInsideValueOnlyLastSuffixRemoved() {
        String value = "a~del~b@x.com";
        String t = Tombstone.apply(value, AT, SEP);
        assertThat(Tombstone.strip(t, SEP)).isEqualTo(value);
        // "~del~b@x.com" is not a suffix: '@' and '.' are not base-36 digits
        assertThat(Tombstone.isTombstoned(value, SEP)).isFalse();
    }
}
