package app.digitallegacy;

import app.digitallegacy.api.ApiFailure;
import app.digitallegacy.domain.InputRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.*;

class InputRulesTest {
    @ParameterizedTest @NullAndEmptySource
    @ValueSource(strings = {"not-email", "x @example.com", "a..b@example.com", ".a@example.com", "a.@example.com", "a@-bad.example"})
    void rejectsInvalidEmail(String email) {
        assertThatThrownBy(() -> InputRules.email(email)).isInstanceOf(ApiFailure.class);
    }

    @Test
    void normalizedEmailAtBoundsAndAbove() {
        assertThat(InputRules.email(" A@B ")).isEqualTo("a@b");
        String max = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61);
        assertThat(max).hasSize(254);
        assertThat(InputRules.email(max)).isEqualTo(max);
        assertThatThrownBy(() -> InputRules.email(max + "d")).isInstanceOf(ApiFailure.class);
        assertThatThrownBy(() -> InputRules.email("a".repeat(65) + "@example.com")).isInstanceOf(ApiFailure.class);
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"12345678901", "\uD800", "\uDC00"})
    void rejectsInvalidPassword(String password) {
        assertThatThrownBy(() -> InputRules.password(password)).isInstanceOf(ApiFailure.class);
    }

    @Test
    void passwordUnicodeExactLimitsAndUnpairedSurrogates() {
        assertThat(InputRules.password("a".repeat(12))).hasSize(12);
        assertThat(InputRules.password("a".repeat(128))).hasSize(128);
        assertThat(InputRules.password("\uD83D\uDD10".repeat(12))).hasSize(24);
        assertThat(InputRules.password("\uD83D\uDD10".repeat(128))).hasSize(256);
        assertThatThrownBy(() -> InputRules.password("\uD83D\uDD10".repeat(129))).isInstanceOf(ApiFailure.class);
        assertThatThrownBy(() -> InputRules.password("a".repeat(12) + "\uD800")).isInstanceOf(ApiFailure.class);
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\t", "\n", "bad\u0000name", "bad\nname"})
    void rejectsInvalidName(String name) {
        assertThatThrownBy(() -> InputRules.name(name)).isInstanceOf(ApiFailure.class);
    }

    @Test
    void nameBoundsUseUnicodeCodePointsAndTrim() {
        assertThat(InputRules.name(" a ")).isEqualTo("a");
        assertThat(InputRules.name("\uD83D\uDD10".repeat(100))).hasSize(200);
        assertThatThrownBy(() -> InputRules.name("\uD83D\uDD10".repeat(101))).isInstanceOf(ApiFailure.class);
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {"1-1-1-1-1", "bad", "00000000000000000000000000000000"})
    void uuidMustBeCanonical(String id) {
        assertThatThrownBy(() -> InputRules.uuid(id)).isInstanceOf(ApiFailure.class);
    }
}
