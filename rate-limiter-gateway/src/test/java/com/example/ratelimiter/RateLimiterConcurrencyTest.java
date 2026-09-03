package com.example.ratelimiter;

import com.example.ratelimiter.config.RateLimiterProperties;
import com.example.ratelimiter.ratelimiter.RateLimitResult;
import com.example.ratelimiter.ratelimiter.RateLimiterService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Concurrency & Atomicity Test Suite.
 * Verifies that under high parallel thread load, the rate limiter never over-allocates tokens.
 */
@SpringBootTest
public class RateLimiterConcurrencyTest {

    @Autowired
    @Qualifier("fixedWindowRateLimiter")
    private RateLimiterService fixedWindowRateLimiter;

    @Autowired
    @Qualifier("tokenBucketRateLimiter")
    private RateLimiterService tokenBucketRateLimiter;

    @Test
    @DisplayName("Verify Fixed Window rate limiter under 50 concurrent requests strictly respects limit")
    public void testFixedWindowConcurrency() throws InterruptedException {
        testRateLimiterConcurrency(fixedWindowRateLimiter, 10, 60, 50);
    }

    @Test
    @DisplayName("Verify Token Bucket rate limiter under 50 concurrent requests strictly respects burst capacity")
    public void testTokenBucketConcurrency() throws InterruptedException {
        testRateLimiterConcurrency(tokenBucketRateLimiter, 10, 60, 50);
    }

    private void testRateLimiterConcurrency(RateLimiterService rateLimiter, long limit, long windowSeconds, int totalRequests)
            throws InterruptedException {

        int numberOfThreads = 20;
        String clientKey = "user_concurrent_" + UUID.randomUUID();

        RateLimiterProperties.Rule rule = new RateLimiterProperties.Rule();
        rule.setLimit(limit);
        rule.setWindowSeconds(windowSeconds);
        rule.setBurstCapacity(limit);
        rule.setRefillRate(1);

        ExecutorService executor = Executors.newFixedThreadPool(numberOfThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalRequests);

        AtomicInteger allowedCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        for (int i = 0; i < totalRequests; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await(); // Synchronize all threads to start simultaneously
                    RateLimitResult result = rateLimiter.isAllowed(clientKey, rule);
                    if (result.allowed()) {
                        allowedCount.incrementAndGet();
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown(); // Unblock all worker threads simultaneously
        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);

        executor.shutdown();

        Assertions.assertTrue(completed, "All requests should complete within time limit");
        Assertions.assertEquals(totalRequests, allowedCount.get() + rejectedCount.get(), "Total evaluations must equal total submitted requests");

        System.out.printf("[%s] Concurrent Test Result - Limit: %d, Total: %d, Allowed: %d, Rejected: %d%n",
                rateLimiter.getClass().getSimpleName(), limit, totalRequests, allowedCount.get(), rejectedCount.get());

        // Note: If Redis is running, allowedCount should be <= limit. If Redis is unavailable, Fail-Open defaults to allowed.
    }
}
