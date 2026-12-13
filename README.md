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

### Service orders

An order is opened for one client and one of that client's vehicles. Both must be active at that moment, and the order starts as `OPEN`.

```mermaid
stateDiagram-v2
    [*] --> OPEN
    OPEN --> IN_PROGRESS
    OPEN --> CANCELLED
    IN_PROGRESS --> WAITING_PARTS
    IN_PROGRESS --> COMPLETED
    IN_PROGRESS --> CANCELLED
    WAITING_PARTS --> IN_PROGRESS
    WAITING_PARTS --> CANCELLED
    COMPLETED --> [*]
    CANCELLED --> [*]
```

| Status          | Can be edited | Meaning                                       |
| --------------- | ------------- | --------------------------------------------- |
| `OPEN`          | yes           | registered, work not started                  |
| `IN_PROGRESS`   | yes           | being worked on                               |
| `WAITING_PARTS` | no            | paused; go back to `IN_PROGRESS` to change it |
| `COMPLETED`     | no            | finished, status is final                     |
| `CANCELLED`     | no            | abandoned, status is final                    |

"Edited" covers the order data and its items.

Completing an order records the completion date. If the entry mileage of the order is higher than the vehicle's current mileage, the vehicle is updated with it.

### Items and totals

Each item is either `SERVICE` (labor) or `PART`, with a description, a quantity of at least 1 and a unit price above zero. The price is the one sent in the request, so it can differ from the product's sale price.

- A `PART` linked to a product takes the quantity out of stock when the item is added. If there is not enough stock, the whole request is rejected.
- A `PART` with no product, and any `SERVICE`, do not touch the inventory.
- Removing an item or cancelling the order puts the parts back in stock.

```
total = services + parts - discount
```

The discount cannot be negative. Updating an order, or adding or removing an item, is rejected if the discount would be larger than services plus parts. An order created with a discount and no items is accepted.

### Inventory

Stock is set when the product is created. Updating the product does not change it; after creation it only changes through service orders or a manual movement:

| Movement     | Effect                                           |
| ------------ | ------------------------------------------------ |
| `IN`         | adds the quantity                                |
| `OUT`        | subtracts the quantity, never below zero         |
| `ADJUSTMENT` | replaces the stock with the quantity (minimum 1) |

Each movement keeps the previous and new quantities, the user and a reason. Movements created by a service order mention its number in the reason.

A product is listed as low stock when it is active and its stock is less than or equal to its minimum stock.

### Registration

| Record   | Required                                      | Unique                                     |
| -------- | --------------------------------------------- | ------------------------------------------ |
| Client   | name                                          | CPF/CNPJ, when filled                      |
| Vehicle  | client, license plate, brand, model           | license plate; chassis number, when filled |
| Product  | name, sale price, stock quantity              | barcode, when filled                       |
| Category | name                                          | name, ignoring case                        |
| User     | name, e-mail, password (6 characters or more) | e-mail                                     |

License plates must be in the old format (`ABC-1234`, hyphen optional) or Mercosul (`ABC1D23`) and are stored in upper case.

Nothing is physically deleted, except service order items. `DELETE` on clients, vehicles, products, categories and users marks the record as inactive, and it can be reactivated. Deactivating a client does not deactivate their vehicles.

### Users and access

There are two roles. `ADMIN` manages users; `OPERADOR`, the default for new users, does not. Everything else is open to both. Any user can read and edit their own profile and change their password.

Inactive users cannot log in or refresh a session.

The first admin is created on startup from `ADMIN_EMAIL` and `ADMIN_PASSWORD`, if that e-mail does not exist yet. Changing the variables later does not change an existing account. The users seeded by the `V1` migration are inserted already disabled and only exist as authors of the sample service orders.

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

Errors come as JSON with `timestamp`, `status`, `error` and `message`; validation errors add an `errors` map by field. Broken business rules and invalid fields return 400, wrong credentials 401, a request without a token 403 and a missing record 404. Messages are mostly in Portuguese.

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

CORS accepts only `http://localhost:4200`, `http://localhost:3000`, `https://dvmotos.com.br` and `https://app.dvmotos.com.br`.

## History

This repository was extracted from the `backend/` folder of `dvmotos` with its commit history preserved.
