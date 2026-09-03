package com.example.ratelimiter.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Custom Actuator & Prometheus Metrics exporter for Rate Limiter events.
 * Exposes metrics under `rate_limiter_requests_total` tagged by decision (allowed/rejected) and path.
 */
@Component
public class RateLimiterMetrics {

    private final MeterRegistry registry;

    public RateLimiterMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordAllowed(String path) {
        Counter.builder("rate_limiter_requests_total")
                .tag("decision", "allowed")
                .tag("path", path)
                .description("Total requests evaluated by rate limiter")
                .register(registry)
                .increment();
    }

    public void recordRejected(String path) {
        Counter.builder("rate_limiter_requests_total")
                .tag("decision", "rejected")
                .tag("path", path)
                .description("Total requests evaluated by rate limiter")
                .register(registry)
                .increment();
    }
}
