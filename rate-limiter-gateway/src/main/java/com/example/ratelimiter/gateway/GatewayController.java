package com.example.ratelimiter.gateway;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Stub Gateway Controller acting as API Proxy layer.
 * Forwards allowed requests to downstream services or returns mock backend responses.
 */
@RestController
@RequestMapping("/api")
public class GatewayController {

    @Value("${gateway.downstream-url:https://httpbin.org}")
    private String downstreamUrl;

    @GetMapping("/v1/hello")
    public ResponseEntity<Map<String, Object>> mockHello(HttpServletRequest request) {
        return ResponseEntity.ok(Map.of(
            "status", "success",
            "message", "Request allowed through Rate Limiter Gateway!",
            "path", request.getRequestURI(),
            "timestamp", System.currentTimeMillis()
        ));
    }

    @GetMapping("/v1/heavy")
    public ResponseEntity<Map<String, Object>> mockHeavyEndpoint(HttpServletRequest request) {
        return ResponseEntity.ok(Map.of(
            "status", "success",
            "endpoint", "Heavy resource endpoint (Strict Rate Limit: 2 req/min)",
            "timestamp", System.currentTimeMillis()
        ));
    }

    @GetMapping("/v1/auth")
    public ResponseEntity<Map<String, Object>> mockAuthEndpoint(HttpServletRequest request) {
        return ResponseEntity.ok(Map.of(
            "status", "success",
            "endpoint", "Auth service endpoint (Limit: 5 req/min)",
            "timestamp", System.currentTimeMillis()
        ));
    }

    // TODO: Downstream RestTemplate / WebClient reverse proxy forwarding logic
}
