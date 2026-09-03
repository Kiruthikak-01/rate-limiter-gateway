package com.example.ratelimiter.ratelimiter;

import com.example.ratelimiter.config.RateLimiterProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * Token Bucket Rate Limiter implementation using an atomic Redis Lua Script.
 *
 * Algorithm Details:
 * 1. Stores bucket state (current tokens & last refill timestamp) in a Redis Hash.
 * 2. On each access, refills tokens continuously based on elapsed time:
 *    tokens = min(burstCapacity, tokens + (now - lastRefill) * refillRate).
 * 3. Atomically consumes requested token if available, returning status and retryAfter seconds.
 */
@Service("tokenBucketRateLimiter")
public class TokenBucketRateLimiter implements RateLimiterService {

    private final StringRedisTemplate redisTemplate;
    private final RedisScript<List> tokenBucketScript;

    private static final String LUA_SCRIPT = """
        local key = KEYS[1]
        local capacity = tonumber(ARGV[1])
        local refill_rate = tonumber(ARGV[2])
        local requested = tonumber(ARGV[3])
        local now = tonumber(ARGV[4])

        local data = redis.call('HMGET', key, 'tokens', 'last_refill')
        local tokens = tonumber(data[1])
        local last_refill = tonumber(data[2])

        if not tokens or not last_refill then
            tokens = capacity
            last_refill = now
        else
            local delta = math.max(0, (now - last_refill) / 1000.0)
            local tokens_to_add = delta * refill_rate
            tokens = math.min(capacity, tokens + tokens_to_add)
            last_refill = now
        end

        local ttl = math.ceil(capacity / math.max(1, refill_rate)) * 2

        if tokens >= requested then
            tokens = tokens - requested
            redis.call('HMSET', key, 'tokens', tokens, 'last_refill', last_refill)
            redis.call('EXPIRE', key, ttl)
            return {1, math.floor(tokens), 0}
        else
            redis.call('HMSET', key, 'tokens', tokens, 'last_refill', last_refill)
            redis.call('EXPIRE', key, ttl)
            local missing = requested - tokens
            local retry_after = math.ceil(missing / math.max(1, refill_rate))
            return {0, 0, retry_after}
        end
        """;

    public TokenBucketRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.tokenBucketScript = new DefaultRedisScript<>(LUA_SCRIPT, List.class);
    }

    @Override
    public RateLimitResult isAllowed(String key, RateLimiterProperties.Rule rule) {
        String redisKey = "rate_limit:token_bucket:" + key;
        long currentTimeMillis = System.currentTimeMillis();

        List<Long> result = redisTemplate.execute(
                tokenBucketScript,
                Collections.singletonList(redisKey),
                String.valueOf(rule.getBurstCapacity()),
                String.valueOf(rule.getRefillRate()),
                "1", // 1 token per request
                String.valueOf(currentTimeMillis)
        );

        if (result == null || result.size() < 3) {
            return RateLimitResult.allowed(rule.getBurstCapacity(), rule.getBurstCapacity() - 1, 1);
        }

        boolean allowed = result.get(0) == 1L;
        long remaining = result.get(1);
        long retryAfter = result.get(2);

        if (allowed) {
            return RateLimitResult.allowed(rule.getBurstCapacity(), remaining, 0);
        } else {
            return RateLimitResult.rejected(rule.getBurstCapacity(), retryAfter > 0 ? retryAfter : 1, retryAfter);
        }
    }
}
