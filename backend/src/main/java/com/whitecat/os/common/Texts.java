package com.whitecat.os.common;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Locale;

public final class Texts {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int MAX_SLUG_BASE_LENGTH = 60;
    private static final int SLUG_SUFFIX_LENGTH = 6;

    private Texts() {
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Normalize blank optional values to null. */
    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Append a random suffix to reduce slug collisions. */
    public static String slugWithSuffix(String name) {
        String base = transliterate(Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT))
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (base.isEmpty()) {
            base = "org";
        }
        if (base.length() > MAX_SLUG_BASE_LENGTH) {
            base = base.substring(0, MAX_SLUG_BASE_LENGTH).replaceAll("-+$", "");
        }
        StringBuilder suffix = new StringBuilder(SLUG_SUFFIX_LENGTH);
        for (int i = 0; i < SLUG_SUFFIX_LENGTH; i++) {
            suffix.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return base + "-" + suffix;
    }

    /** Handle letters not decomposed by Unicode normalization. */
    private static String transliterate(String lowercase) {
        return lowercase
                .replace("ł", "l")
                .replace("ø", "o")
                .replace("đ", "d")
                .replace("ð", "d")
                .replace("ß", "ss")
                .replace("æ", "ae")
                .replace("œ", "oe")
                .replace("þ", "th");
    }
}
