package com.whitecat.os.auth;

import com.whitecat.os.common.ApiException;
import java.nio.charset.StandardCharsets;

/**
 * BCrypt only reads the first 72 BYTES of a password, so a 72-character password written in a
 * multi-byte script can exceed it. Validating bytes (not characters) avoids silent truncation or an
 * exception from the encoder.
 */
public final class PasswordPolicy {

    public static final int MIN_CHARS = 10;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static boolean fitsBcrypt(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
    }

    /** @throws ApiException 400 WEAK_PASSWORD when the password is too short or too long for BCrypt */
    public static void requireAcceptable(String password) {
        if (password == null || password.codePointCount(0, password.length()) < MIN_CHARS) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Password must be at least " + MIN_CHARS + " characters");
        }
        if (!fitsBcrypt(password)) {
            throw ApiException.badRequest("WEAK_PASSWORD",
                    "Password is too long (at most " + MAX_BYTES + " bytes; non-Latin characters use more than one)");
        }
    }
}
