# DrinkPro Desktop Client

A standalone Java 17 Swing ordering client, maintained separately from the backend. It uses Java `HttpClient` and Jackson to communicate with DrinkPro's HTTP API.

## Requirements
- JDK 17 or newer
- Maven 3.8+
- DrinkPro API listening at `http://localhost:8080` by default

## Run
From this directory:

```bash
mvn clean package
java -jar target/drinkpro-desktop.jar
```

Set a different API base URL with `-Ddrinkpro.api=http://host:port` before the jar name.

## Features
- Login via `POST /api/auth/login`, retaining the returned bearer token and displaying full name/role.
- Branch selection from `GET /api/branches`; branch-specific catalog via `GET /api/drinks?branchId=<UUID>`.
- Local quantity cart and order placement via `POST /api/orders` with `{branchId, items:[{drinkId,quantity}]}`.
- Order history via `GET /api/orders/mine`.
- Networking is off the Swing event thread. Connection failures, HTTP errors and invalid JSON are surfaced in the UI.

The client tolerates common response array wrappers (`content`, `data`, `items`, `branches`, `drinks`, `orders`, `results`) and common drink/branch field aliases. Adjust `DrinkProApp`'s field aliases if backend response shapes change. Expected API contract: login request `{email,password}` and response containing `token`, `role`, `fullName`; branches and drinks return arrays (or a supported wrapper); order endpoints use the schemas described above.
