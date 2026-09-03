package com.example.ratelimiter.ratelimiter;

import com.example.ratelimiter.config.RateLimiterProperties;

/**
 * Strategy interface for rate limiting algorithms.
 * Allows swapping algorithms (Fixed Window, Token Bucket, Sliding Window) without modifying the Filter or Gateway.
 */
public interface RateLimiterService {

    /**
     * Checks if a request identified by key is allowed based on the provided rule.
     *
     * @param key  The rate limiting key (e.g. client IP, API key, user ID).
     * @param rule The rule configuration (limit, window, burst, refill rate).
     * @return RateLimitResult indicating allowed/rejected and header metadata.
     */
    RateLimitResult isAllowed(String key, RateLimiterProperties.Rule rule);

    /**
     * Simplified convenience method.
     *
     * @param key The rate limiting key.
     * @return true if allowed, false otherwise.
     */
    default boolean isAllowed(String key) {
        return isAllowed(key, new RateLimiterProperties.Rule()).allowed();
    }
}
