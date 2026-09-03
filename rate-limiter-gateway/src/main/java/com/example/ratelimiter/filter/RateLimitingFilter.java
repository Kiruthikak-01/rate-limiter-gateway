package com.example.ratelimiter.filter;

import com.example.ratelimiter.config.RateLimiterProperties;
import com.example.ratelimiter.observability.RateLimiterMetrics;
import com.example.ratelimiter.ratelimiter.RateLimitResult;
import com.example.ratelimiter.ratelimiter.RateLimiterService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

/**
 * Early HTTP Servlet Filter for Rate Limiting.
 *
 * Capabilities:
 * - Dynamically routes evaluation to Fixed Window or Token Bucket based on application.yml algorithm setting.
 * - Extracts client keys from API key header, X-Forwarded-For, or remote IP address.
 * - Enforces Fail-Open policy when Redis cluster experiences outages to preserve system availability.
 * - Attaches standard rate limiting HTTP headers (X-RateLimit-Limit, X-RateLimit-Remaining, Retry-After).
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitingFilter.class);

    private final Map<String, RateLimiterService> rateLimiterServices;
    private final RateLimiterProperties properties;
    private final RateLimiterMetrics metrics;

    public RateLimitingFilter(
            @Qualifier("fixedWindowRateLimiter") RateLimiterService fixedWindowRateLimiter,
            @Qualifier("tokenBucketRateLimiter") RateLimiterService tokenBucketRateLimiter,
            RateLimiterProperties properties,
            RateLimiterMetrics metrics) {
        this.rateLimiterServices = Map.of(
                "fixed-window", fixedWindowRateLimiter,
                "token-bucket", tokenBucketRateLimiter
        );
        this.properties = properties;
        this.metrics = metrics;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();
        RateLimiterProperties.Rule rule = properties.getRuleForPath(path);

        String rateLimitKey = resolveClientKey(request, path);
        RateLimiterService service = selectService(properties.getAlgorithm());

        RateLimitResult result;
        try {
            result = service.isAllowed(rateLimitKey, rule);
        } catch (Exception ex) {
            log.error("Redis connection error or rate limiter failure for key {}. Executing Fail-Open policy.", rateLimitKey, ex);
            // Fail-Open Policy: Allow request through to prevent cascading service outages
            result = RateLimitResult.fallbackAllowed();
        }

        // Attach Rate Limit headers if available
        if (result.limit() >= 0) {
            response.setHeader("X-RateLimit-Limit", String.valueOf(result.limit()));
            response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, result.remaining())));
            response.setHeader("X-RateLimit-Reset", String.valueOf(result.resetSeconds()));
        }

        if (result.allowed()) {
            metrics.recordAllowed(path);
            filterChain.doFilter(request, response);
        } else {
            metrics.recordRejected(path);
            response.setHeader("Retry-After", String.valueOf(result.retryAfterSeconds()));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");
            response.getWriter().write("""
                {
                  "error": "Too Many Requests",
                  "message": "Rate limit exceeded. Please retry after seconds.",
                  "retryAfterSeconds": %d
                }
                """.formatted(result.retryAfterSeconds()));
        }
    }

    private RateLimiterService selectService(String algorithm) {
        RateLimiterService service = rateLimiterServices.get(algorithm);
        if (service == null) {
            log.warn("Unknown algorithm '{}', defaulting to fixed-window", algorithm);
            return rateLimiterServices.get("fixed-window");
        }
        return service;
    }

    private String resolveClientKey(HttpServletRequest request, String path) {
        // Priority 1: Custom API Key Header
        String apiKey = request.getHeader("X-API-Key");
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            return "api_key:" + apiKey.trim() + ":" + path;
        }

        // Priority 2: X-Forwarded-For IP address (for load balancer / proxy client identification)
        String clientIp = request.getHeader("X-Forwarded-For");
        if (clientIp != null && !clientIp.trim().isEmpty()) {
            String primaryIp = clientIp.split(",")[0].trim();
            return "ip:" + primaryIp + ":" + path;
        }

        // Priority 3: Fallback to direct Remote Address
        return "ip:" + request.getRemoteAddr() + ":" + path;
    }
}
