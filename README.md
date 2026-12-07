# 🏥 Patient Management System

A Java 17 microservices project for patient registration, billing workflows, authentication, and analytics. Spring Cloud Gateway validates JWTs, Kafka coordinates patient/billing events, and services own their PostgreSQL databases.

An optional **Spring AI staff assistant** uses **OpenAI** for chat and embeddings, calls read-only patient/analytics tools, and stores its semantic index in **pgvector**. It is available to admins through the gateway.

---

## 📌 Table of Contents

- [Architecture Overview](#architecture-overview)
- [Tech Stack](#tech-stack)
- [Services](#services)
- [Communication Patterns](#communication-patterns)
- [Security](#security)
- [Features](#features)
- [Getting Started](#getting-started)
- [API Documentation](#api-documentation)
- [AI Staff Assistant](#ai-staff-assistant)
- [Infrastructure](#infrastructure)
- [Verification and Limitations](#verification-and-limitations)
- [Project Structure](#project-structure)

---

## Architecture Overview

```mermaid
flowchart TD
    Client[Client / Postman] --> Gateway[API Gateway :4004]
    Gateway --> Auth[Auth Service :4005]
    Gateway --> Patient[Patient Service :4000]
    Gateway --> Analytics[Analytics Service :4002]
    Gateway --> AI[AI Service :4006 - optional ai profile]
    Auth --> AuthDB[(Auth DB)]
    Patient --> PatientDB[(Patient DB)]
    Patient -->|documents| S3[(AWS S3 - LocalStack locally)]
    Analytics --> AnalyticsDB[(Analytics DB)]
    Patient -->|patient events| Kafka[Kafka]
    Kafka --> Billing[Billing Service :4001]
    Billing --> BillingDB[(Billing DB)]
    Billing -->|billing.events| Kafka
    Kafka -->|billing outcomes| Patient
    Kafka --> Analytics
    AI -->|read-only REST tools| Patient
    AI -->|read-only REST tools| Analytics
    AI -->|chat and embeddings| OpenAI[OpenAI API]
    AI --> VectorDB[(AI DB - PostgreSQL + pgvector)]
    Gateway -. discovery .-> Consul[Consul]
    AI -. discovery .-> Consul
    Gateway -. blacklist and rate limits .-> Redis[Redis]
```

The AI service accesses patient and analytics data through their APIs, not their
private databases. OpenAI can request a tool call; Spring AI executes the Java
method and sends its result back for answer generation. The gateway returns the
final response to the client. AI does not subscribe to Kafka or call billing directly.

ELK collects configured logs and Zipkin receives tracing data. These infrastructure
services are separate from the request's business logic.

---

## Tech Stack

| Category | Technology |
|---|---|
| **Core services** | Spring Boot 3.4.12 · Spring Cloud 2024.0.1 |
| **Gateway and AI service** | Spring Boot 3.5.10 · Spring Cloud 2025.0.1 |
| **AI integration** | Spring AI 1.1.8 · OpenAI chat and embeddings |
| **Language** | Java 17 |
| **Database** | PostgreSQL per service; PostgreSQL 16 + pgvector for the AI index |
| **Migrations** | Flyway |
| **Messaging** | Apache Kafka (KRaft mode) |
| **Serialization** | Protocol Buffers (protobuf) |
| **Caching** | Redis |
| **Service Discovery** | HashiCorp Consul |
| **API Gateway** | Spring Cloud Gateway (WebFlux) |
| **RPC** | gRPC |
| **Security** | JWT (JJWT) · Spring Security |
| **Resilience** | Resilience4j (Circuit Breaker) |
| **Logging** | ELK Stack (Elasticsearch · Logstash · Kibana) |
| **Tracing** | OpenTelemetry · Zipkin |
| **Email** | JavaMailSender · Mailtrap |
| **Containerization** | Docker · Docker Compose |
| **Object storage** | AWS S3 (AWS SDK for Java v2) · LocalStack for local development |

---

## Services

###  Auth Service (:4005)
Handles authentication and authorization.
- JWT access tokens (15 min) + refresh tokens (7 days)
- BCrypt password hashing (strength 12)
- Public registration always creates `ROLE_USER`
- Redis token blacklist on logout
- Admin force-logout also revokes the refresh token. Disable is permanent in the database.

###  Patient Service (:4000)
Core CRUD operations for patient management.
- REST API with pagination and filtering
- New patients stay `PENDING` until billing answers. No answer within 2 minutes, or a billing failure, sets `FAILED`.
- Outbox row is marked published only after Kafka acks the record
- Optional `Idempotency-Key` header. The response is cached in Redis for 24 hours.
- Redis caching (1 min list · 10 min single)
- Document upload to S3 (PDF, PNG, JPEG; up to 10MB). Keys are generated server-side as `patients/{id}/<uuid>.<ext>`; the client's filename is never used.
- Requires the gateway internal token plus `X-User-Email` / `X-User-Role`. A direct call with a forged role is rejected.

###  Billing Service (:4001)
Manages patient billing accounts.
- Kafka consumer creates the billing account, then publishes `billing.events`
- gRPC server is still in this service. Patient creation does not call it.
- Failed records are retried, then published to a DLT. The DLT listener logs them.

###  Analytics Service (:4002)
Event processing and enrichment.
- Kafka consumer for patient and billing events
- Wikipedia API — disease information enrichment
- RestCountries API — country data enrichment
- CompletableFuture — parallel API calls
- Circuit Breaker — prevents cascade failures
- Welcome email notifications via Mailtrap

### AI Service (:4006, optional)
Admin-only staff assistant, enabled with the Compose `ai` profile.
- OpenAI chat through Spring AI `ChatClient`; default model `gpt-4.1-mini`
- Read-only tools for patient lookup, filtered pages, current counts, analytics, and semantic search
- OpenAI `text-embedding-3-small` embeddings configured to 768 dimensions
- Own `ai-service-db` with pgvector; schema managed by Flyway
- User-scoped conversation history: 10 messages, 30-minute idle expiry, up to 1,000 sessions
- Eight tool calls per turn; input capped at 4,000 characters and model output at 2,048 tokens
- Explicit admin indexing; no automatic background or Kafka index refresh
- Separate HTTP clients for external OpenAI traffic and Consul-discovered internal services

###  API Gateway (:4004)
Single entry point for all clients.
- JWT validation + Redis blacklist check
- `ROLE_ADMIN` can call any method. `ROLE_USER` is GET only.
- Rate limiting (token bucket · Redis)
- Consul service discovery (`lb://` URIs)
- Replaces any client-sent `X-User-Email` / `X-User-Role` and sets them from the token, along with `X-Internal-Token`

---

## Communication Patterns

```
REST    clients → gateway → services
Kafka   patient, billing, and analytics
```

```text
Kafka Topics:
  patient        → patient.created events (protobuf)
  billing.events → billing.created/failed (protobuf)
  patient.DLT    → failed patient events (DLQ)
  billing.events.DLT → failed billing events (DLQ)
```

---

## Security

The stack is HTTP on localhost, not TLS. Checks that are actually in the code:

```
1. JWT signature      — HMAC-SHA384, checked at the gateway
2. Token blacklist    — Redis, logout
3. User blacklist     — Redis, admin force-logout (refresh token included)
4. Role check         — gateway, patient-service, and ai-service
5. Internal token     — patient-service and ai-service verify trusted identity headers
6. Rate limit         — Redis token bucket at the gateway
7. @PreAuthorize      — analytics summary and the admin API
```

| Role | Access |
|---|---|
| `ROLE_ADMIN` | All operations (GET · POST · PUT · PATCH · DELETE) |
| `ROLE_USER` | GET only |
| Analytics summary | `ROLE_ADMIN` only |
| AI chat, index, session deletion | `ROLE_ADMIN` only |
| Patient statistics and AI read views | `ROLE_ADMIN` only |

---

## Features

### Distributed Systems Patterns
- ✅ **Saga** — patient stays `PENDING` until billing reports back, or the 2 minute timeout fires
- ✅ **Outbox** — the patient row and the event row commit together. Kafka publish happens after the commit, and only an acked send is marked published.
- ✅ **Circuit breaker** — Resilience4j around the Wikipedia and country calls in analytics
- ✅ **Idempotency-Key** — optional. Same key returns the cached create response for 24 hours. The request body is not hashed.
- ✅ **DLT** — a record that still fails after 3 retries is published to `*.DLT` and logged

### Observability
- ✅ **Centralized Logging** — ELK Stack (Kibana index: `patient-management-*`)
- ✅ **Distributed Tracing** — OpenTelemetry + Zipkin (100% sampling)
- ✅ **Health checks** — Actuator, used by Consul and Compose

### AI Capabilities
- **Live tool calls** — current patient facts come from service APIs; analytics counts are event-based.
- **Semantic retrieval** — pgvector selects up to five candidates; the service fetches their current records and filters stale/deleted matches.
- **Conversation isolation** — history is keyed by authenticated owner and session ID.
- **Read-only access** — no tool can create, update, or delete patients.
- **Sanitized API errors** — provider/service failures return a generic 503; logs may contain provider error details.

### Performance
- ✅ **Redis cache** — patient list for 1 minute, one patient for 10 minutes
- ✅ **Parallel calls** — analytics fetches disease and country info together
- ✅ **Kafka** — patient creation does not wait on billing. The HTTP call returns while the patient is still `PENDING`.

---

## Getting Started

### Prerequisites

```bash
Docker Desktop (with Docker Compose)
Java 17+
Maven 3.9+
```

### 1. Clone repository

```bash
git clone https://github.com/om15-EC/patient-management.git
cd patient-management
```

### 2. Create `.env` file

```bash
cp .env.example .env
# Edit .env with your values
```

Required environment variables:
```env
DB_USERNAME=your_db_username
DB_PASSWORD=your_db_password
JWT_SECRET=your_base64_encoded_secret_min_32_chars
JWT_EXPIRATION=900000
MAILTRAP_HOST=sandbox.smtp.mailtrap.io
MAILTRAP_PORT=2525
MAILTRAP_USERNAME=your_mailtrap_username
MAILTRAP_PASSWORD=your_mailtrap_password
```

Leave `REDIS_PASSWORD` and `INTERNAL_API_SECRET` blank unless you want your own values. Compose then uses `dev-redis-password` and `dev-internal-token`. Kafka and the billing host are already set in `docker-compose.yml`.

### 3. Build proto-common

```bash
cd proto-common
mvn clean install -DskipTests
cd ..
```

### 3b. LocalStack (local AWS S3)

Patient documents are stored in S3. Locally, [LocalStack](https://www.localstack.cloud/) emulates it on port 4566. Current LocalStack images need an auth token: create a free account, then add it to `.env`:

```dotenv
LOCALSTACK_AUTH_TOKEN=your_localstack_auth_token
```

Without it the container exits with code 55. After starting the stack (next step), create the bucket once; the `localstack-data` volume keeps it across restarts:

```bash
AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION=us-east-1 \
  aws --endpoint-url=http://localhost:4566 s3 mb s3://patient-documents
```

### 4. Start the regular services

```bash
docker compose up --build -d
```

This command excludes `ai-service` and `ai-service-db`; no OpenAI key is required
for the regular stack. To include the AI components, add these settings to `.env`:

```dotenv
OPENAI_API_KEY=your_openai_api_key
OPENAI_CHAT_MODEL=gpt-4.1-mini
OPENAI_EMBEDDING_MODEL=text-embedding-3-small
```

Then run:

```bash
docker compose --profile ai up --build -d
```

Use an OpenAI API key with available API credits. A ChatGPT account or a rate-limit
"Free tier" label alone does not establish available API credits. Keep `.env`
private; it is ignored by Git. Use synthetic patient records for demos: prompts,
tool results, and embedding text can be sent to OpenAI.

### 5. Verify services are running

```bash
docker compose --profile ai ps
```

Check each enabled service's status and logs. Most containers should be `healthy`. Auth can stay `unhealthy`: its healthcheck calls `curl`, and that image does not have `curl`. Check `docker compose logs auth-service` if login fails.

### 6. Register a user

Public registration only accepts `ROLE_USER`. There is no `name` field.

```bash
curl -X POST http://localhost:4004/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "email": "admin@example.com",
    "password": "Admin@1234",
    "role": "ROLE_USER"
  }'
```

To make that user an admin, update the auth database:

```bash
docker exec -it auth-service-db psql -U your_db_username -d db \
  -c "UPDATE users SET role = 'ROLE_ADMIN' WHERE email = 'admin@example.com';"
```

`your_db_username` is the `DB_USERNAME` value from `.env`.

### 7. Login and get token

```bash
curl -X POST http://localhost:4004/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "admin@example.com",
    "password": "Admin@1234"
  }'
```

### 8. Stop the stack or reload AI settings

```bash
# Stop all services, including the optional AI containers; preserve database volumes
docker compose --profile ai down

# Reload changed AI environment variables without rebuilding source
docker compose --profile ai up -d --force-recreate ai-service
```

Use `--build` when source or dependencies change. `docker compose restart` alone
does not load an updated `.env`. A plain `down` can leave AI-profile containers
attached to the network; include `--profile ai` when stopping the full stack.
Do not use `down -v` for a routine restart: it removes database volumes.

---

## API Documentation

### Auth Service (`/api/v1/auth`)

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/register` | None | Register a `ROLE_USER` |
| POST | `/login` | None | Login → get JWT tokens |
| POST | `/logout` | Bearer | Blacklist current token |
| POST | `/refresh` | Refresh-Token header | Get new access token |

### Admin (`/api/admin`) — ROLE_ADMIN only

| Method | Endpoint | Description |
|---|---|---|
| POST | `/logout/{email}` | Force logout. Kills the refresh token too. |
| POST | `/disable/{email}` | Disable the account in Postgres and revoke sessions |

### Patient Service (`/api/patients`) — via Gateway

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| GET | `/` | USER/ADMIN | Get all patients (paginated) |
| GET | `/statistics` | ADMIN | Current total, active, pending, and failed patient counts |
| GET | `/{id}` | USER/ADMIN | Get patient by ID |
| POST | `/` | ADMIN | Create patient |
| PUT | `/{id}` | ADMIN | Update patient |
| PATCH | `/{id}` | ADMIN | Partial update |
| DELETE | `/{id}` | ADMIN | Delete patient |
| POST | `/{id}/documents` | ADMIN | Upload a document (multipart `file`) to S3; returns `201` with its key |

```bash
curl -X POST http://localhost:4004/api/patients/$PATIENT_ID/documents \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -F "file=@report.pdf;type=application/pdf"
```

Empty files and types other than PDF/PNG/JPEG return `400`; an unknown patient returns `404` before anything is written to S3.

### AI Service (`/api/ai`) — ROLE_ADMIN only

All requests use the gateway at `http://localhost:4004` and an admin bearer token.

| Method | Endpoint | Description |
|---|---|---|
| POST | `/chat` | Ask a question; optional `sessionId` continues a conversation |
| POST | `/index` | Reconcile current patient documents into the OpenAI vector index |
| DELETE | `/session/{id}` | Clear only the authenticated user's conversation |

Patient-service also exposes admin-only read views through the gateway at
`GET /api/patients/ai`, `/api/patients/ai/by-email?email=...`, and
`/api/patients/ai/{id}`. AI tools use their internal service routes.

---

## AI Staff Assistant

### Try a chat request

After logging in as an admin, set `ACCESS_TOKEN` in your terminal to the returned
access token and send:

```bash
curl -X POST http://localhost:4004/api/ai/chat \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"message":"How many patients are active and pending?","sessionId":"demo-1"}'
```

The response contains `response`, `sessionId`, and `timestamp`. Continue with the
same session ID for follow-ups. For semantic questions, first populate the index:

```bash
curl -X POST http://localhost:4004/api/ai/index \
  -H "Authorization: Bearer $ACCESS_TOKEN"
```

Then ask a question such as "Find patients with lung-related conditions." Exact
lookups and counts do not need a populated vector index. Semantic matches are
approximate retrieval results, not diagnoses or exhaustive patient counts.

### Database and provider migration

- `ai-service-db` runs `pgvector/pgvector:pg16`, owns database `ai_db`, and exposes
  PostgreSQL on `localhost:5436` for local inspection.
- Flyway V1 preserves the original `vector_store` table. V2 creates the active
  `vector_store_openai` table and its HNSW cosine index.
- Old embeddings are not reused or deleted. Reindex through `/api/ai/index` to
  generate OpenAI vectors; both document and query vectors must use the same model.
- Changing only the chat model does not require reindexing. Changing the embedding
  model requires deliberate full re-embedding, even if dimensions remain 768.

### Troubleshooting the generic 503 response

`{"error":"AI or a required service is unavailable. Please try again later."}`
is the application's sanitized error response. Check `docker compose logs ai-service`
for the underlying cause without publishing keys or patient data.

The last reported OpenAI error was `insufficient_quota` / `credit_balance_exhausted`.
It means the key's organization has no usable prepaid credits remaining. Resolve
billing and retry; adding credits alone does not require a new key or Docker rebuild.
A healthy container does not prove successful model inference or semantic retrieval.

The AI-service configuration, API examples, indexing flow, and current limitations
are described in this README. The implementation is under `ai-service/src`.

## Infrastructure

### Patient statistics for the AI assistant

Call `GET http://localhost:4004/api/patients/statistics` with an admin bearer token.
The response is calculated in one database query, without caching or loading patient records:

```json
{"total":42,"active":35,"pending":5,"failed":2}
```

These are counts of records currently in the patient database, not historical billing
failures. Patients deleted by the existing billing failure handler are not counted.
The patient service also requires the trusted gateway internal token and admin role.

### Service Ports

| Service | Port | Debug Port |
|---|---|---|
| API Gateway | 4004 | 5009 |
| Auth Service | 4005 | 5005 |
| Patient Service | 4000 | 5006 |
| Billing Service | 4001 | 5007 |
| Analytics Service | 4002 | 5008 |
| AI Service (optional, localhost only) | 4006 | — |
| AI PostgreSQL/pgvector (optional, localhost only) | 5436 → container 5432 | — |
| Kafka | 9092 | — |
| Redis | 6379 | — |
| Consul UI | 8500 | — |
| Elasticsearch | 9200 | — |
| Kibana | 5601 | — |
| Zipkin | 9411 | — |
| LocalStack (S3) | 4566 | — |


## Verification and Limitations

The OpenAI migration passed a clean AI-service compilation and **all 11 tests**.
Tests cover provider configuration with a fake key, request security/validation,
conversation isolation, tool dispatch/budget, document identity, and stale-result
filtering. They do not call OpenAI or verify retrieval quality against a live database.

```bash
# Compile without starting Docker or making provider requests
mvn -f ai-service/pom.xml -DskipTests compile

# Run the AI service's local test suite
mvn -f ai-service/pom.xml clean test

# Validate Compose without printing resolved secrets
docker compose --profile ai config --quiet
```

Current design limitations:

- Conversation history is in memory and is lost on restart; multiple instances do not share it.
- Indexing is manual and synchronous. Updates/deletions require reindexing, and concurrent patient writes can affect offset-based scans.
- Content hashes do not include the embedding model/version; a model change needs explicit index migration.
- Tool usage is requested by the prompt, not guaranteed for every answer. Generated answers need behavioral evaluation.
- HTTP timeouts are per call, with no overall chat-turn deadline or complete spending budget.
- S3 access uses LocalStack's `test` credentials and an endpoint override. Running against real AWS needs the default credentials chain (an IAM role), which `S3Config` does not switch to yet.
- Shared internal secrets and development credentials are not a production service-identity design. Analytics access also relies on deployment/network trust.

This is a development/portfolio implementation with documented tests and limitations,
not a production-readiness claim.

## Project Structure

```
patient-management/
├── proto-common/               ← Shared protobuf contracts
│   └── src/main/proto/
│       ├── billing_service.proto
│       ├── patient_event.proto
│       └── billing_event.proto
├── auth-service/               ← Authentication service
├── patient-service/            ← Patient CRUD service
├── billing-service/            ← Billing service (Kafka consumer, gRPC server unused by patient create)
├── analytics-service/          ← Analytics + enrichment service
├── api-gateway/                ← Spring Cloud Gateway
├── ai-service/                 ← Optional Spring AI + OpenAI assistant
│   ├── src/main/java/          ← Controller, tools, orchestration, clients, security
│   ├── src/main/resources/db/migration/  ← Flyway V1 + V2 vector schemas
│   └── src/test/java/          ← AI service tests
├── logstash/
│   └── pipeline/
│       └── logstash.conf       ← Log pipeline config
├── docker-compose.yml          ← Full stack orchestration
├── .env.example                ← Environment template
├── Dockerfile.patient-service
├── Dockerfile.billing-service
├── Dockerfile.analytics-service
└── Dockerfile.ai-service
```

---

## License

MIT License — feel free to use for learning and reference.
