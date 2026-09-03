package com.example.ratelimiter.ratelimiter;

import com.example.ratelimiter.config.RateLimiterProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * Fixed Window Rate Limiter implementation using an atomic Redis Lua Script.
 *
 * Algorithm Details:
 * 1. Computes window bucket ID based on currentTimeMillis / (windowSeconds * 1000).
 * 2. Executes Lua script to atomically INCR request count and set EXPIRE on first request.
 * 3. Returns RateLimitResult indicating allowed/rejected status, remaining tokens, and TTL.
 */
@Service("fixedWindowRateLimiter")
public class FixedWindowRateLimiter implements RateLimiterService {

    private final StringRedisTemplate redisTemplate;
    private final RedisScript<List> fixedWindowScript;

    private static final String LUA_SCRIPT = """
        local key = KEYS[1]
        local limit = tonumber(ARGV[1])
        local window = tonumber(ARGV[2])

        local current = redis.call('INCR', key)
        if current == 1 then
            redis.call('EXPIRE', key, window)
        end

        local ttl = redis.call('TTL', key)
        if current > limit then
            return {0, 0, ttl}
        else
            local remaining = limit - current
            return {1, remaining, ttl}
        end
        """;

    public FixedWindowRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.fixedWindowScript = new DefaultRedisScript<>(LUA_SCRIPT, List.class);
    }

    @Override
    public RateLimitResult isAllowed(String key, RateLimiterProperties.Rule rule) {
        long currentWindow = System.currentTimeMillis() / (rule.getWindowSeconds() * 1000);
        String redisKey = "rate_limit:fixed:" + key + ":" + currentWindow;

        List<Long> result = redisTemplate.execute(
                fixedWindowScript,
                Collections.singletonList(redisKey),
                String.valueOf(rule.getLimit()),
                String.valueOf(rule.getWindowSeconds())
        );

        if (result == null || result.size() < 3) {
            return RateLimitResult.allowed(rule.getLimit(), rule.getLimit() - 1, rule.getWindowSeconds());
        }

        boolean allowed = result.get(0) == 1L;
        long remaining = result.get(1);
        long ttlSeconds = result.get(2);

        if (allowed) {
            return RateLimitResult.allowed(rule.getLimit(), remaining, ttlSeconds);
        } else {
            return RateLimitResult.rejected(rule.getLimit(), ttlSeconds > 0 ? ttlSeconds : 1, ttlSeconds);
        }
    }
}
