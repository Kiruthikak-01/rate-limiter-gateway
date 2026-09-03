package com.example.ratelimiter;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.*;
import static io.gatling.javaapi.http.HttpDsl.*;

/**
 * Complete Gatling Load Testing Simulation.
 * Simulates high-concurrency traffic targeting the Nginx Round-Robin load balancer (port 8080).
 * Run via Maven: `mvn gatling:test`
 */
public class RateLimiterSimulation extends Simulation {

    HttpProtocolBuilder httpProtocol = http
            .baseUrl("http://localhost:8080")
            .acceptHeader("application/json")
            .userAgentHeader("Gatling/RateLimiterTest");

    ScenarioBuilder standardUserScenario = scenario("Standard User Traffic Pattern")
            .exec(
                http("GET /api/v1/hello - Standard User")
                    .get("/api/v1/hello")
                    .header("X-API-Key", "gatling_user_key_1")
                    .check(status().in(200, 429))
            )
            .pause(Duration.ofMillis(200));

    ScenarioBuilder heavyUserScenario = scenario("Heavy User Strict Limit Scenario")
            .exec(
                http("GET /api/v1/heavy - Heavy Rate Limit Endpoint")
                    .get("/api/v1/heavy")
                    .header("X-API-Key", "gatling_heavy_key_2")
                    .check(status().in(200, 429))
            );

    {
        setUp(
            standardUserScenario.injectOpen(
                rampUsersPerSec(5).to(50).during(Duration.ofSeconds(10)),
                constantUsersPerSec(50).during(Duration.ofSeconds(20))
            ),
            heavyUserScenario.injectOpen(
                atOnceUsers(10)
            )
        ).protocols(httpProtocol);
    }
}
