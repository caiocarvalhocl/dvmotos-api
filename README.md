# DV Motos API

REST API for a motorcycle workshop: clients, vehicles, parts inventory and service orders. Built with Java 21 and Spring Boot 3.2, with PostgreSQL and Flyway migrations.

The Angular frontend lives in [caiocarvalhocl/dvmotos](https://github.com/caiocarvalhocl/dvmotos), where it runs as a public demo with an in-memory API. This repository is the real backend that the frontend talks to outside demo mode.

## What it does

- JWT authentication with login and refresh. Two roles, `ADMIN` and `OPERADOR`; user management is restricted to admins.
- Clients and vehicles, including old and Mercosul license plate validation.
- Products with categories, a low-stock listing and a stock movement history.
- Service orders with service and part items, and status transitions (open, in progress, waiting for parts, completed, cancelled).
- Schema and seed data versioned with Flyway. The users seeded by `V1` are disabled by `V2` unless their password was already changed, and the initial admin is created from `ADMIN_EMAIL` and `ADMIN_PASSWORD` on first start.
- OpenAPI documentation with Swagger UI.

## Stack

Java 21, Spring Boot 3.2, Spring Security, Spring Data JPA, PostgreSQL 16, Flyway, JJWT, springdoc-openapi, JUnit 5, H2 for tests, Docker, GitHub Actions.

## Run with Docker

```bash
cp .env.example .env
docker compose up -d --build
```

Fill in `.env` first. `JWT_SECRET` must be a Base64 string of at least 32 bytes; generate it with `openssl rand -base64 64`. The API listens on `http://localhost:8080/api` and Swagger UI is at `http://localhost:8080/api/swagger-ui.html`.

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

The suite has unit tests for the services and request validation, and integration tests with MockMvc against an in-memory H2 database (profile `test`, no external services needed).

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

## History

This repository was extracted from the `backend/` folder of `dvmotos` with its commit history preserved.
