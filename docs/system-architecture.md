# DrinkPro architecture

```mermaid
flowchart LR
  A[Admin Swing desktop<br/>Nairobi HQ] -->|HTTPS REST + bearer auth| API[Spring Boot REST API]
  C1[Customer Swing desktop<br/>Nakuru] -->|HTTPS REST + bearer auth| API
  C2[Customer Swing desktop<br/>Mombasa] -->|HTTPS REST + bearer auth| API
  C3[Customer Swing desktop<br/>Kisumu] -->|HTTPS REST + bearer auth| API
  API -->|JDBC over TLS| DB[(Supabase PostgreSQL)]
  API --> AUTH[BCrypt password verification<br/>role checks]
```

Every desktop is a separate client process and does not hold database credentials. The API is the trust boundary: it authenticates users, validates access and applies business rules. Customer ordering uses one database transaction to reserve stock, write the order, persist line-price snapshots, record inventory movement and trigger low-stock notices. PostgreSQL constraints and guarded stock updates prevent negative inventory. The diagram depicts the intended deployed topology; local development may run the API on the same computer as the database.

## Data flow: place order

```mermaid
sequenceDiagram
 participant UI as Customer Swing client
 participant API as Spring Boot API
 participant DB as PostgreSQL
 UI->>API: POST /api/orders (bearer token, branch, items)
 API->>API: Authenticate customer; validate request
 API->>DB: Begin transaction; lock matching stock rows
 DB-->>API: Current prices and locked stock rows
 API->>DB: Guarded decrement + order/order-items + audit
 API->>DB: Commit transaction
 API-->>UI: Order number and total
```
