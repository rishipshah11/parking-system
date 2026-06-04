# 🅿️ Parking Lot Management System

> Production-ready parking system built with **LLD** principles and **System Design** patterns.
> **Database: MySQL 8.0**

---

## 🏗️ Architecture

```
Client → API Gateway (Rate Limiting) → Load Balancer → Parking Service
                                                             │
                        ┌────────────────────────────────────┤
                        │                                    │
                  Kafka Event Bus                      Redis Cluster
                  ├── parking.slot.booked             ├── Slot availability cache
                  ├── parking.slot.released           ├── Distributed locks
                  └── parking.payment.retry           └── Idempotency store
                        │
          ┌─────────────┼─────────────┐
          │             │             │
   Notification    Analytics     Payment Retry
   Consumer        Consumer      Consumer
```

---

## ✅ System Design Patterns

| Pattern | Where | Why |
|---|---|---|
| **Distributed Lock** (Redisson) | `SlotAllocationService` | Prevents race condition on slot booking |
| **Redis Cache** (Cache-Aside) | `SlotQueryService` | Absorbs read-heavy availability queries |
| **Kafka Event Bus** | Publisher + Consumers | Async notifications, analytics, payment retry |
| **Circuit Breaker** (Resilience4j) | Payment call | Graceful fallback if payment service is down |
| **Rate Limiting** (Bucket4j) | `RateLimitingFilter` | API throttle across instances |
| **CQRS** | Separate services + datasources | Scales reads independently from writes |
| **Idempotency Keys** | Booking API | Safe retries — no duplicate bookings |
| **Optimistic Locking** | `ParkingSlot @Version` | Stale update protection |

---

## 📁 Project Structure

```
parking-system/
├── .github/workflows/ci.yml
├── docker-compose.yml               # MySQL + Redis + Kafka
├── pom.xml
└── src/main/java/com/parking/
    ├── config/
    │   ├── CacheConfig.java         # Redis TTLs per cache
    │   ├── DataSourceConfig.java    # CQRS: write + read MySQL datasources
    │   ├── KafkaConfig.java
    │   ├── RateLimitProperties.java
    │   └── RedissonConfig.java
    ├── controller/
    │   └── ParkingController.java
    ├── domain/
    │   ├── Booking.java
    │   ├── Floor.java
    │   └── ParkingSlot.java
    ├── dto/                         # 8 DTOs
    ├── event/                       # 4 events + Publisher + Consumer
    ├── exception/                   # 4 exceptions + GlobalExceptionHandler
    ├── filter/
    │   └── RateLimitingFilter.java
    ├── repository/
    │   ├── write/                   # SlotWriteRepo, BookingWriteRepo → MySQL Primary
    │   └── read/                    # SlotReadRepo, BookingReadRepo  → MySQL Replica
    └── service/
        ├── command/SlotAllocationService.java
        ├── query/SlotQueryService.java
        ├── PricingService.java
        ├── PaymentService.java
        ├── NotificationService.java
        └── AnalyticsService.java
```

---

## 🚀 Running Locally

### 1. Start infrastructure
```bash
docker-compose up -d
```
Starts: MySQL 8.0, Redis 7, Kafka, Zookeeper.

### 2. Run the app
```bash
./mvnw spring-boot:run
```

### 3. Swagger UI
```
http://localhost:8080/swagger-ui.html
```

---

## 📡 API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/v1/parking/floors/{n}/slots` | Available slots (cached 30s) |
| `GET` | `/api/v1/parking/summary` | Full lot summary (cached 60s) |
| `GET` | `/api/v1/parking/slots/count` | Count by type + floor (cached 15s) |
| `POST` | `/api/v1/parking/slots/allocate` | Book a slot |
| `POST` | `/api/v1/parking/bookings/{id}/release` | Exit + compute charges |
| `DELETE` | `/api/v1/parking/bookings/{id}` | Cancel a booking |
| `GET` | `/api/v1/parking/bookings/{id}` | Booking details |

### Sample: Allocate Slot
```bash
curl -X POST http://localhost:8080/api/v1/parking/slots/allocate \
  -H "Content-Type: application/json" \
  -H "X-Idempotency-Key: $(uuidgen)" \
  -d '{
    "floorNumber": 1,
    "vehicleType": "FOUR_WHEELER",
    "vehicleNumber": "MH12AB1234"
  }'
```

---

## 🧪 Tests
```bash
./mvnw test
```

## 🐳 Services

| Service | Port |
|---|---|
| MySQL (primary) | 3306 |
| Redis | 6379 |
| Kafka | 9092 |
| Zookeeper | 2181 |
