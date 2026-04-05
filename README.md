# Account Load Service

A Java Spring Boot application that processes fund loading into customer accounts with velocity limit enforcement. The service accepts or declines load attempts in real-time based on configurable daily and weekly limits.

## Problem

Customer accounts need protection against excessive fund loading. This service enforces three velocity rules per customer:

- **$5,000/day** — maximum load amount per calendar day (UTC)
- **$20,000/week** — maximum load amount per ISO week (Monday to Sunday)
- **3 loads/day** — maximum number of accepted transactions per day

Declined loads do not count toward any limit. Duplicate requests (same `id` + `customer_id`) are silently ignored.

## Tech Stack

- **Java 17** / **Spring Boot 3.2.5**
- **Spring Data JPA** with **H2** in-memory database
- **Maven** build tool
- **JUnit 5** + **Mockito** + **AssertJ** for testing
- **Lombok** for boilerplate reduction

## Project Structure

```
com.venn.accountload
├── AccountLoadApplication.java          # Spring Boot entry point
├── config/
│   ├── AppConfig.java                   # Bean configuration (Clock)
│   └── VelocityLimitProperties.java     # Externalized limit config
├── controller/
│   └── AccountLoadController.java       # REST endpoint
├── dto/
│   ├── LoadRequest.java                 # Inbound JSON model
│   └── LoadResponse.java                # Outbound JSON model
├── entity/
│   ├── LoadTransaction.java             # Accepted transactions ledger
│   ├── ProcessedLoad.java               # Idempotency register
│   └── ProcessedLoadId.java             # Composite key for ProcessedLoad
├── exception/
│   ├── DuplicateLoadException.java      # Thrown on duplicate (id, customer_id)
│   ├── GlobalExceptionHandler.java      # Maps exceptions to HTTP responses
│   └── InvalidLoadRequestException.java # Malformed request data
├── repository/
│   ├── LoadTransactionRepository.java   # Daily/weekly aggregate queries
│   └── ProcessedLoadRepository.java     # Duplicate check queries
└── service/
    └── AccountLoadService.java          # Core business logic
```

## Execution Flow

1. **Request arrives** at `POST /api/v1/addFund` with JSON body containing `id`, `customer_id`, `load_amount`, and `time`.

2. **Validation** — Spring validates required fields (`@NotBlank`). Invalid requests return `400 Bad Request`.

3. **ID parsing** — String IDs from JSON are parsed to `Long` for efficient database storage.

4. **Duplicate check** — The service checks the `processed_loads` table for an existing `(loadId, customerId)` pair. Duplicates return `204 No Content` with no body.

5. **Amount parsing** — The dollar-formatted string (e.g., `"$3,318.47"`) is parsed to `BigDecimal`. Zero and negative amounts are rejected.

6. **Time boundary calculation** — UTC day boundaries (midnight to midnight) and ISO week boundaries (Monday to Monday) are computed from the transaction time.

7. **Velocity limit evaluation** (fail-fast order):
   - **Daily load count** — cheapest check, simple integer comparison
   - **Daily amount limit** — sum of accepted loads today + proposed amount vs $5,000
   - **Weekly amount limit** — sum of accepted loads this week + proposed amount vs $20,000

8. **Persistence** — If accepted, the transaction is saved to `load_transactions`. Regardless of outcome, the result is recorded in `processed_loads` for idempotency.

9. **Response** — Returns `200 OK` with `{"id": "...", "customer_id": "...", "accepted": true/false}`.

## Database Schema

**load_transactions** — Ledger of accepted fund loads:
| Column | Type | Description |
|--------|------|-------------|
| id | UUID | Primary key (auto-generated) |
| load_id | BIGINT | Load request ID |
| customer_id | BIGINT | Customer ID |
| amount | DECIMAL(12,2) | Load amount |
| transaction_time | TIMESTAMP | Time of the load |
| created_at | TIMESTAMP | Record creation time |

**processed_loads** — Idempotency register (tracks all processed requests):
| Column | Type | Description |
|--------|------|-------------|
| load_id | BIGINT | Composite PK part 1 |
| customer_id | BIGINT | Composite PK part 2 |
| accepted | BOOLEAN | Whether load was accepted |
| processed_at | TIMESTAMP | Processing time |

## Build & Run

```bash
# Build and run all tests
mvn clean install

# Start the application
mvn spring-boot:run
```

The application starts on `http://localhost:8080`.

## API Usage

**Add Fund:**
```bash
curl -X POST http://localhost:8080/api/v1/addFund \
  -H "Content-Type: application/json" \
  -d '{"id":"1","customer_id":"100","load_amount":"$500.00","time":"2024-01-15T10:00:00Z"}'
```

**Responses:**
- `200 OK` — Load processed (check `accepted` field)
- `204 No Content` — Duplicate request, ignored
- `400 Bad Request` — Validation error

## Configuration

Limits are configurable in `application.yml`:

```yaml
velocity:
  daily-amount-limit: 5000.00
  weekly-amount-limit: 20000.00
  daily-load-count-limit: 3
```
