# MarketLens — Live E-commerce Price Intelligence

MarketLens discovers products from authorized retailer APIs, records market observations, ranks currently available offers with an explainable model, and notifies users when a real price reaches their target.

**There is no demo catalog and no synthetic price fallback.** An unconfigured deployment contains zero products and the UI reports that live-source setup is required.

## Live sources

MarketLens is connected to the owner's Real-Time Product Search subscription through RapidAPI. Searches fetch live US Google Shopping listings, normalize the returned stores and offers, and persist price observations. Selecting a product then fetches that product's current seller offers—including retailers such as Amazon, Walmart, eBay, Target, and Best Buy when the provider returns them. SharpAPI remains optional until a specific enrichment endpoint or custom-workflow slug is selected.

## What is implemented

- Live search followed by normalized persistence and ranking
- On-demand live refresh, bounded retries, request timeouts, and provider failure isolation
- GTIN/UPC-first identity matching, then brand + MPN, then normalized brand + title
- Price-change snapshots and statistical deal verdicts based on observed history
- Explainable weighted ranking with price, trust, delivery, popularity, and deal signals
- PostgreSQL-backed accounts, BCrypt passwords, and JWT sessions
- Owner-scoped alerts and a transactional notification outbox
- In-app alert notifications backed by the durable outbox
- Redis caching, Flyway migrations, RFC 9457 errors, OpenAPI, Actuator, Prometheus, and OpenTelemetry
- WireMock-ready provider contract tests, optional PostgreSQL Testcontainers validation, CI, and a k6 load test
- Responsive live-data UI with product selection, imagery, freshness, price history, transparent ranking, retailer links, registration, and alerts
- Grounded AI shopping assistant with persistent conversations, live product context, cited OpenAI web research, Reddit-aware review analysis, account preferences, and automatic Gemini fallback

## Architecture

```text
Browser -> Nginx -> Spring Boot API
                         |-- live discovery -> configured market-data APIs
                         |-- identity resolver -> GTIN -> brand+MPN -> normalized title
                         |-- PostgreSQL (users, catalog, observations, alerts, outbox)
                         |-- Redis (short-lived query and ranking cache)
                         |-- scheduled availability and price refresh
                         |-- owner-scoped in-app alert notifications
                         `-- Prometheus metrics + optional OTLP traces
```

## Configure live data

Create the local environment file:

```bash
cp .env.example .env
```

Configure the RapidAPI app key and the host copied from the subscribed API's generated code snippet:

```dotenv
RAPIDAPI_KEY=your-app-key
RAPIDAPI_HOST=real-time-product-search.p.rapidapi.com
JWT_SECRET=a-random-secret-of-at-least-32-characters
OPENAI_API_KEY=your-openai-project-key
GEMINI_API_KEY=your-gemini-api-key
```

Credentials stay server-side and must never be committed.

## AI shopping assistant

The floating **Ask AI** control attaches the currently selected product and its live US offers to each question. OpenAI's Responses API is the primary provider and may use live web search for cited customer-feedback research, including Reddit. Gemini Flash Lite is the automatic fallback when OpenAI is unavailable. The fallback stays grounded in MarketLens data but does not claim live review research or citations.

The model never supplies marketplace prices from memory: prices, shipping, availability, retailer names, rankings, and purchase links come from MarketLens. Conversations are persisted server-side, while authenticated users can save budget, retailer, shipping, and delivery preferences. Price-alert changes still require an explicit user action through the **Track price** control.

API billing is separate from a ChatGPT subscription. Configure available credits in the OpenAI platform for primary-provider and cited web-search support. Rotate any key that has been shared outside a secure secret manager.

## Run

Requirements: Docker with Compose.

```bash
docker compose up --build
```

- UI: http://localhost:3001
- API documentation: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health
- Prometheus metrics: http://localhost:8080/actuator/prometheus

This release intentionally replaces the old seeded schema. If an older local Compose volume contains the previous demo migration, recreate that development database once before starting this version.

## How live search works

1. The API asks every configured adapter for the US market.
2. Provider responses are validated and normalized.
3. Products are matched by GTIN, then brand + MPN, then normalized brand + title.
4. Offers are upserted idempotently and price changes create immutable observations.
5. Query and ranking caches are invalidated.
6. The API returns only offers the provider currently reports as available.

Each user search performs a fresh provider lookup and records new observations. Opening a product performs a seller-offers lookup and caches its result for five minutes, so switching back to the same product does not immediately consume another provider request. Idle scheduled polling is intentionally disabled for this adapter so a limited RapidAPI plan is not consumed while nobody is searching. Provider failures are isolated and measured.

## Accounts and notifications

Users register from the UI; passwords are BCrypt hashes in PostgreSQL. JWT authentication keeps each watchlist and alert private. Trigger creation and outbox insertion happen in one database transaction, and notifications are displayed in the authenticated application. SMTP and external OIDC dependencies are intentionally not part of this version.

## Tests

```bash
cd backend
mvn verify
```

The suite covers the RapidAPI search and seller-offer contracts, recommendation behavior, deal analysis, idempotent ingestion, price snapshots, stale-offer retirement, alert concurrency/outbox behavior, and application startup. The PostgreSQL migration test runs when Docker is available and skips cleanly otherwise.

Run the search load profile with [k6](https://k6.io/):

```bash
k6 run performance/search-load.js
```

## Observability

Start the optional metrics stack:

```bash
docker compose --profile observability up --build
```

- Prometheus: http://localhost:9090
- Grafana: http://localhost:3002

The API publishes ingestion success/failure, alert, JVM, HTTP, database-pool, and cache metrics. Configure `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` to export traces to an OpenTelemetry collector.

## Honest current boundaries

- MarketLens can compare multiple listings/providers when their identifiers resolve to the same product. Ambiguous title-only matches deliberately remain separate to avoid false comparisons.
- Price history begins when this deployment first observes a product; retailer APIs do not necessarily license historical prices.
- Taxes, duties, and currency conversion are not guessed. They should be added only through a licensed tax/FX source with destination and timestamp provenance.
- A production deployment still needs managed secrets, a domain, TLS, backups, quota monitoring, and provider terms compliance.
