# DV Motos API

REST API for a motorcycle workshop: clients, vehicles, parts inventory and service orders. Built with Java 21 and Spring Boot 3.5, with PostgreSQL and Flyway migrations.

The Angular frontend lives in [caiocarvalhocl/dvmotos](https://github.com/caiocarvalhocl/dvmotos), where it runs as a public demo with an in-memory API. This repository is the real backend that the frontend talks to outside demo mode.

## The workshop flow

A client brings in a motorcycle. The attendant registers the client and the vehicle, if they are new, and opens a service order. The order collects labor and parts; parts leave the inventory as soon as they are added. The mechanic moves the order through its statuses until it is completed or cancelled.

```mermaid
erDiagram
    CLIENT ||--o{ VEHICLE : owns
    CLIENT ||--o{ SERVICE_ORDER : requests
    VEHICLE ||--o{ SERVICE_ORDER : receives
    USER ||--o{ SERVICE_ORDER : opens
    SERVICE_ORDER ||--o{ SERVICE_ORDER_ITEM : contains
    PRODUCT |o--o{ SERVICE_ORDER_ITEM : "used in"
    CATEGORY |o--o{ PRODUCT : groups
    PRODUCT ||--o{ STOCK_MOVEMENT : records
```

## Business rules

See [docs/business-rules.md](docs/business-rules.md).

## API

The base path is `/api`. The full reference is in Swagger UI, at `http://localhost:8080/api/swagger-ui.html`.

| Path              | Content                                              |
| ----------------- | ---------------------------------------------------- |
| `/auth`           | login and refresh                                    |
| `/users`          | own profile, user management                         |
| `/clients`        | clients                                              |
| `/vehicles`       | vehicles, lookup by plate or client                  |
| `/categories`     | product categories                                   |
| `/products`       | products, barcode lookup, low stock, stock movements |
| `/service-orders` | orders, items, status changes, history by vehicle    |

`POST /auth/login` returns an access token, valid for 24 hours, and a refresh token, valid for 7 days. Send the access token as `Authorization: Bearer <token>`. To renew it, call `POST /auth/refresh?refreshToken=<token>`.

Errors come as JSON with `timestamp`, `status`, `error` and `message`; validation errors add an `errors` map by field. Broken business rules and invalid fields return 400, wrong credentials 401, a request without a token or with an invalid refresh token 401, an action the role does not allow 403 and a missing record 404. Messages are in Portuguese.

## Stack

Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA, PostgreSQL 16, Flyway, JJWT, springdoc-openapi, JUnit 5, H2 for tests, Docker, GitHub Actions.

## Run with Docker

```bash
cp .env.example .env
docker compose up -d --build
```

Fill in `.env` first. `JWT_SECRET` must be a Base64 string of at least 32 bytes; generate it with `openssl rand -base64 64`. The API listens on `http://localhost:8080/api`.

## Run locally

Requires JDK 21, Maven and a PostgreSQL instance.

```bash
export DB_USER=dvmotos DB_PASSWORD=... JWT_SECRET=... ADMIN_EMAIL=... ADMIN_PASSWORD=...
mvn spring-boot:run
```

`DB_HOST`, `DB_PORT` and `DB_NAME` default to `localhost`, `5432` and `dvmotos`.

## Tests

```bash
mvn verify
```

The suite has unit tests for the services and request validation, and integration tests with MockMvc against an in-memory H2 database (profile `test`, no external services needed). See [docs/testing.md](docs/testing.md) for the conventions.

## Pipeline

Every pull request and push to `main` runs on GitHub Actions:

- Tests on JDK 21.
- CodeQL analysis for Java.
- gitleaks over the full history.
- Dependency review on pull requests.
- Docker image build, published to `ghcr.io/caiocarvalhocl/dvmotos-api` from `main`.

Dependabot checks Maven, GitHub Actions and Docker dependencies weekly.

## Using it with the frontend

Start the API as above, then run `npm install && npm start` inside the `frontend/` folder of the `dvmotos` repository. Its development environment points at `http://localhost:8080/api`. The frontend's Cypress suite expects this API running with an H2 profile, as described in that repository's README.

Browsers may only call the API from the origins listed in `CORS_ALLOWED_ORIGINS`, separated by commas. It defaults to `http://localhost:4200`. When the frontend is served from another address, set it in `.env` (or export it when running without Docker) and restart the API:

```bash
CORS_ALLOWED_ORIGINS=http://192.168.0.10,http://localhost:4200
```

Each entry must match the address shown by the browser, including the scheme and port: `http://192.168.0.10` and `http://192.168.0.10:4200` are different origins.

## History

This repository was extracted from the `backend/` folder of `dvmotos` with its commit history preserved.
