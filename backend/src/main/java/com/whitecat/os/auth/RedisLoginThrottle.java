package com.whitecat.os.auth;

import com.whitecat.os.common.ApiException;
import com.whitecat.os.config.AppProperties;
import com.whitecat.os.security.Tokens;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Shared throttle for multi-instance deployments (THROTTLE_MODE=redis). Keys are hashed: no emails in Redis. */
@Component
@ConditionalOnProperty(prefix = "app.throttle", name = "mode", havingValue = "redis")
public class RedisLoginThrottle implements LoginThrottle {

    private static final DefaultRedisScript<Long> RECORD_FAILURE = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 or redis.call('PTTL', KEYS[1]) < 0 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    private final StringRedisTemplate redis;
    private final int maxAttempts;
    private final Duration window;

    public RedisLoginThrottle(StringRedisTemplate redis, AppProperties properties) {
        this.redis = redis;
        this.maxAttempts = properties.throttle().maxAttempts();
        this.window = properties.throttle().window();
    }

    @Override
    public int maxAttempts() {
        return maxAttempts;
    }

    @Override
    public void check(String key, int limit) {
        String value = redis.opsForValue().get(redisKey(key));
        if (value != null && Integer.parseInt(value) >= limit) {
            throw ApiException.tooManyRequests("Too many failed attempts. Please try again later.");
        }
    }

    @Override
    public void recordFailure(String key) {
        redis.execute(RECORD_FAILURE, List.of(redisKey(key)), Long.toString(window.toMillis()));
    }

    @Override
    public void reset(String key) {
        redis.delete(redisKey(key));
    }

    private static String redisKey(String key) {
        return "login-fail:" + Tokens.sha256Hex(key);
    }
}
