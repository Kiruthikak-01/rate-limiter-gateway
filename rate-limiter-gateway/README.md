# Distributed Rate Limiter + API Gateway

A modular Java 17 / Spring Boot 3.x project implementing a distributed, Redis-backed rate limiter usable as gateway middleware in front of downstream microservices, correct across multiple application instances.

---

## 🏗️ Architecture Overview

```
                        +----------------------+
                        |   Client / Gatling   |
                        +----------+-----------+
                                   |
                                   v
                        +----------+-----------+
                        | Nginx Load Balancer  |
                        |     (Port 8080)      |
                        +----+------------+----+
                             |            |
                 (Round-Robin)|            |(Round-Robin)
                             v            v
            +----------------+--+      +--+----------------+
            |  Gateway Instance 1|      |  Gateway Instance 2|
            |    (Port 8081)    |      |    (Port 8082)    |
            +--------+----------+      +----------+---------+
                     |                            |
                     +--------------+-------------+
                                    |
                                    v (Lettuce Client / Atomic Lua Scripts)
                        +-----------+----------+
                        |    Redis Cluster     |
                        |     (Port 6379)      |
                        +----------------------+
```

### Key Modules & Responsibilities
- **`config/`**: Lettuce `RedisTemplate` configuration and externalized `application.yml` rule binding (`RateLimiterProperties`).
- **`ratelimiter/`**: `RateLimiterService` interface with `FixedWindowRateLimiter` and `TokenBucketRateLimiter` strategy stubs (TODO: Lua scripts for Stage 3 & 4).
- **`filter/`**: `RateLimitingFilter` (`OncePerRequestFilter`) intercepting early HTTP requests, appending headers (`X-RateLimit-*`, `Retry-After`), returning HTTP 429 on rate limit breaches, and handling fail-open/fail-closed policy decisions.
- **`gateway/`**: Routing & mock proxy layer forwarding allowed requests to downstream services.
- **`observability/`**: Spring Boot Actuator + Micrometer Prometheus counters tracking allowed vs. rejected requests.
- **`docker/`**: Multi-instance Docker Compose setup with Redis & Nginx load balancing for cross-instance correctness validation.
- **`test/`**: Concurrency test stub (`ExecutorService`) and Gatling load testing simulation stub (`RateLimiterSimulation`).

---

## 🚀 Quickstart & Setup Instructions

### Prerequisites
- Java 17+
- Maven 3.8+
- Docker & Docker Compose

### 1. Build Local Application
```bash
./mvnw clean package -DskipTests
```

### 2. Launch Distributed Cluster via Docker Compose
```bash
docker-compose up --build
```
This spins up:
- Redis server on `localhost:6379`
- `gateway-app-1` on `localhost:8081`
- `gateway-app-2` on `localhost:8082`
- Nginx Round-Robin LB on `localhost:8080`

### 3. Verification Endpoints
- **Proxy Endpoint**: `GET http://localhost:8080/api/v1/hello`
- **Strict Endpoint**: `GET http://localhost:8080/api/v1/heavy`
- **Actuator Health**: `GET http://localhost:8080/actuator/health`
- **Prometheus Metrics**: `GET http://localhost:8080/actuator/prometheus`

### 4. Running Concurrency & Load Tests
- **JUnit Concurrency Test**:
  ```bash
  ./mvnw test -Dtest=RateLimiterConcurrencyTest
  ```
- **Gatling Load Test**:
  ```bash
  ./mvnw gatling:test
  ```

---

## 📋 Stages & TODO Checklist for Self-Implementation

- [ ] **Stage 1 & 2**: Scaffold project & verify filter interception (*Completed in Boilerplate*)
- [ ] **Stage 3**: Implement Fixed Window Lua script & atomic `INCR` / `EXPIRE` logic in `FixedWindowRateLimiter.java`.
- [ ] **Stage 4**: Implement Token Bucket Lua script & refill math in `TokenBucketRateLimiter.java`.
- [ ] **Stage 5**: Complete `RateLimiterConcurrencyTest.java` assertions using `ExecutorService` & `CountDownLatch`.
- [ ] **Stage 6**: Configure Gatling injection profiles in `RateLimiterSimulation.java` and record baseline metrics.

---

## 📊 Performance & Test Results (Template)

*Fill in this section after implementing the Lua scripts and running tests.*

### 1. Maximum Sustained Throughput (RPS)
- **Fixed Window Algorithm**: `_____ req/sec`
- **Token Bucket Algorithm**: `_____ req/sec`
- **P99 Latency Impact**: `_____ ms`

### 2. Redis Failure Behavior Evaluation
- **Fail-Open Policy Result**: `[ ] Requests allowed through during Redis outage`
- **Fail-Closed Policy Result**: `[ ] Requests rejected with 503 / 429 during Redis outage`

### 3. Cross-Instance Correctness Verification
- **Test Setup**: 2 Spring Boot instances behind Nginx LB sending `100` total requests against a limit of `10`.
- **Actual Allowed Requests**: `_____`
- **Actual Rejected Requests**: `_____`
- **Conclusion**: `[ ] Zero over-allocation observed across distributed nodes`
