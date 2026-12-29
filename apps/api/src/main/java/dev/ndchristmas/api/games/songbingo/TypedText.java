package dev.ndchristmas.api.games.songbingo;

import java.util.regex.Pattern;

/** Tidies what people type, so two texts that look the same are the same. */
final class TypedText {

    /** Soft hyphen, zero-width space, word joiner, byte order mark and direction marks. */
    private static final Pattern INVISIBLE =
        Pattern.compile("[\\u00AD\\u180E\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2060-\\u2064\\u2066-\\u2069\\uFEFF]");
    /** Any run of spaces, the non-breaking ones included. */
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}\\u0085]+");
    private static final Pattern FORMAT = Pattern.compile("\\p{Cf}");

    private TypedText() {
    }

    /** What is stored and shown. */
    static String clean(String text) {
        if (text == null) {
            return "";
        }
        return SPACES.matcher(INVISIBLE.matcher(text).replaceAll("")).replaceAll(" ").strip();
    }

    /**
     * What is compared (ignoring case). Unlike {@link #clean}, it also drops the joiners that emoji
     * and some scripts need for display. An empty result means there is nothing to read.
     */
    static String comparable(String text) {
        return text == null ? "" : clean(FORMAT.matcher(text).replaceAll(""));
    }
}
