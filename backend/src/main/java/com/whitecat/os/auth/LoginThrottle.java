package com.whitecat.os.auth;

/** Limits repeated failed credential attempts per key (e.g. client address + email, or the account alone). */
public interface LoginThrottle {

    /** Failures allowed per window for a normal (per client + email) key. */
    int maxAttempts();

    /** @throws com.whitecat.os.common.ApiException 429 when the key has reached {@code limit} failures in the window */
    void check(String key, int limit);

    /** @throws com.whitecat.os.common.ApiException 429 when the key is currently locked out */
    default void check(String key) {
        check(key, maxAttempts());
    }

    void recordFailure(String key);

    void reset(String key);
}
