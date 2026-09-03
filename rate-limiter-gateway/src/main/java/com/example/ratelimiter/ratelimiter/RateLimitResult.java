package com.example.ratelimiter.ratelimiter;

/**
 * Result object produced by RateLimiterService evaluations.
 * Contains decision flag and metadata used for standard HTTP response headers
 * (e.g. X-RateLimit-Limit, X-RateLimit-Remaining, Retry-After).
 */
public record RateLimitResult(
    boolean allowed,
    long limit,
    long remaining,
    long retryAfterSeconds,
    long resetSeconds
) {
    public static RateLimitResult allowed(long limit, long remaining, long resetSeconds) {
        return new RateLimitResult(true, limit, remaining, 0, resetSeconds);
    }

    public static RateLimitResult rejected(long limit, long retryAfterSeconds, long resetSeconds) {
        return new RateLimitResult(false, limit, 0, retryAfterSeconds, resetSeconds);
    }

    public static RateLimitResult fallbackAllowed() {
        return new RateLimitResult(true, -1, -1, 0, 0);
    }
}
