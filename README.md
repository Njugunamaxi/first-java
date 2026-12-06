# DrinkPro — Refresh Your World

A university-project starter for a distributed drinks ordering and inventory system. The repository separates a Spring Boot REST API, PostgreSQL database migrations and an independently runnable Java Swing desktop client. Desktop clients connect only to the API; they never receive database credentials.

## Current scope

The backend has customer registration/login, public branch and available-catalogue endpoints, transactional ordering with stock checks, customer order history, and administrator dashboard/orders/inventory endpoints. Passwords are BCrypt-hashed. Stock reductions, order lines, audit transactions, and low-stock notices occur within the order transaction. Initial branches, drinks and sample inventory are seeded by the Flyway migration.

This is a functional starting implementation, not a production-hardened deployment: bearer sessions are currently in-memory and expire on server restart; payment is simulated; administrators can create/update catalogue or stock only after those management endpoints/UI are added. Do not use real customer data or real payments until security and operational review is completed.

## Requirements

Java 17+, Maven 3.8+, and PostgreSQL 14+ (a Supabase PostgreSQL connection is suitable). For a local database, create an empty database named `drinkpro`. The backend reads `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `ADMIN_EMAIL` and `ADMIN_PASSWORD` from the environment. Never commit secrets or place database credentials in the desktop app.

```sh
cd backend
export DATABASE_URL='jdbc:postgresql://localhost:5432/drinkpro'
export DATABASE_USER='postgres'
export DATABASE_PASSWORD='your-local-password'
export ADMIN_EMAIL='admin@example.com'
export ADMIN_PASSWORD='replace-with-a-long-unique-password'
mvn spring-boot:run
```

For Supabase, use the JDBC connection string and credentials provided in the project's database connection settings. Keep them as server-side environment variables. The first startup runs the versioned SQL migration. The optional admin account is created only when both admin environment variables are set.

## Desktop client

See `desktop-client/README.md` for build and launch instructions. Set `DRINKPRO_API_URL` to the API base URL if it is not `http://localhost:8080/api`.

## API outline

- `POST /api/auth/register` — customer signup (`fullName`, `email`, `phone`, `password`)
- `POST /api/auth/login` — returns an in-memory bearer token, `role`, and `fullName`
- `GET /api/branches`
- `GET /api/drinks?branchId=<uuid>`
- `POST /api/orders` — authenticated customer; `branchId`, `items: [{drinkId, quantity}]`
- `GET /api/orders/mine` — authenticated customer's orders
- `GET /api/admin/dashboard`, `/api/admin/orders`, `/api/admin/inventory` — admin only

## Database

The baseline schema is at `backend/src/main/resources/db/migration/V1__initial_schema.sql`; it creates branches, users, drinks, branch inventory, orders/items, audit transactions and notifications, and seeds four branches and four example drinks. The standalone copy under `database/` is intended for project submission and reference.

## Verify

```sh
cd backend && mvn test
```

Then run the server, register a customer via the API, log in, fetch a branch and its drinks, and submit an order. Confirm that stock is decremented and the order is visible in `/api/orders/mine`. Test concurrent ordering against limited stock before relying on the application. Never report tests as passing unless they have actually been run.

## Project files

- `backend/` — Spring Boot REST API and database migration
- `desktop-client/` — Java Swing client
- `database/` — schema/seed reference
- `docs/` — architecture and setup notes
