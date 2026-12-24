package app.digitallegacy.domain;

import app.digitallegacy.api.ApiFailure;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public final class InputRules {
    // Conservative unquoted mailbox syntax; domain labels are 1..63 and local part is 1..64.
    private static final String LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
    private static final Pattern EMAIL = Pattern.compile(
            "^(?!\\.)(?![^@]*\\.\\.)[a-z0-9!#$%&'*+/=?^_`{|}~.-]{1,64}(?<!\\.)@" + LABEL + "(?:\\." + LABEL + ")*$");
    private static final Pattern UUID_TEXT = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private InputRules() { }

    public static String email(String input) {
        require(Objects.nonNull(input));
        String value = input.strip().toLowerCase(Locale.ROOT);
        require(value.length() >= 3 && value.length() <= 254 && EMAIL.matcher(value).matches());
        return value;
    }

    public static String password(String input) {
        require(Objects.nonNull(input));
        int size = input.codePointCount(0, input.length());
        require(size >= 12 && size <= 128);
        require(validUnicode(input));
        return input;
    }

    public static String name(String input) {
        require(Objects.nonNull(input));
        String value = input.strip();
        int size = value.codePointCount(0, value.length());
        require(StringUtils.hasText(value) && size <= 100 && validUnicode(value));
        require(value.codePoints().noneMatch(Character::isISOControl));
        return value;
    }

    private static boolean validUnicode(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (i + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(++i))) return false;
            } else if (Character.isLowSurrogate(ch)) return false;
        }
        return true;
    }

    public static UUID uuid(String text) {
        require(Objects.nonNull(text) && UUID_TEXT.matcher(text).matches());
        return UUID.fromString(text);
    }

    public static void require(boolean condition) {
        if (!condition) throw new ApiFailure(ApiFailure.Code.VALIDATION_FAILED);
    }
}
