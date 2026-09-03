package com.example.ratelimiter.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/**
 * Externalized rate-limiting configuration bound from application.yml (prefix: rate-limiter).
 * Includes global defaults and per-route overrides.
 */
@ConfigurationProperties(prefix = "rate-limiter")
public class RateLimiterProperties {

    private String algorithm = "fixed-window";
    private Rule defaultRule = new Rule();
    private Map<String, Rule> routeRules = new HashMap<>();

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public Rule getDefaultRule() {
        return defaultRule;
    }

    public void setDefaultRule(Rule defaultRule) {
        this.defaultRule = defaultRule;
    }

    public Map<String, Rule> getRouteRules() {
        return routeRules;
    }

    public void setRouteRules(Map<String, Rule> routeRules) {
        this.routeRules = routeRules;
    }

    /**
     * Resolves the rate-limiting Rule for a given URI path.
     * Falls back to defaultRule if no specific route rule matches.
     */
    public Rule getRuleForPath(String path) {
        return routeRules.getOrDefault(path, defaultRule);
    }

    public static class Rule {
        private long limit = 10;
        private long windowSeconds = 60;
        private long burstCapacity = 15;
        private long refillRate = 2;

        public long getLimit() {
            return limit;
        }

        public void setLimit(long limit) {
            this.limit = limit;
        }

        public long getWindowSeconds() {
            return windowSeconds;
        }

        public void setWindowSeconds(long windowSeconds) {
            this.windowSeconds = windowSeconds;
        }

        public long getBurstCapacity() {
            return burstCapacity;
        }

        public void setBurstCapacity(long burstCapacity) {
            this.burstCapacity = burstCapacity;
        }

        public long getRefillRate() {
            return refillRate;
        }

        public void setRefillRate(long refillRate) {
            this.refillRate = refillRate;
        }
    }
}
