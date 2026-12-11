# Pharm-Easy — Pharmacy ordering demo

**From catalogue to collection. Minus the friction.**

A mobile-first pharmacy ordering prototype with a customer catalogue and a simulated pharmacist desk. Browse illustrated products, submit a mock order and manage its collection status. Java underneath, a clean browser interface on top.

## Why this exists

An AI-assisted rebuild inspired by my university Pharm-Easy mobile application coursework, originally using Java, SQL and Android Studio. This version is a new web implementation, not the original Android source or a native Android application.

## What it does

- Eight sample products, original fictional packaging illustrations, category filters and search.
- Basket management, server-calculated totals and stock reservation.
- Order lifecycle: Pending → Accepted → Ready → Collected, or Pending → Declined (restores stock).
- Pharmacist desk with order counts and status updates.
- Optional persistent SQLite database, plus a dependency-free in-memory mode.

## Under the hood

Java 17+, JDK HTTP server, JDBC/SQLite, HTML, CSS and vanilla JavaScript. Prices are integer pence. The Java service validates product IDs, quantities and state transitions. SQL mode uses parameterised queries and transactions to keep stock and orders consistent. The browser calls same-origin endpoints only. The server binds to loopback, not the public internet.

## Try it locally

Open `preview.html` for a standalone mock demo, or use JDK 17 or newer from the project directory:

```sh
javac -d out src/Main.java
java -cp out Main --memory
```

Open http://127.0.0.1:18765/ in your browser. In-memory orders reset when the server stops.

For SQLite persistence, install Maven and use:

```sh
mvn compile exec:java
```

Maven downloads the SQLite JDBC dependency from Maven Central on the first run. A local `pharm-easy.db` file is created. It is excluded by `.gitignore`.

## API

| Method | Route | Purpose |
|---|---|---|
| GET | `/api/products` | Catalogue and stock |
| GET | `/api/orders` | List demo orders |
| POST | `/api/orders` | Submit form-encoded product IDs and quantities |
| POST | `/api/orders/{id}/status` | Update status |

POST requests require `X-Demo-Request: 1` and form URL encoding. This is a local demo safety check, not authentication.

## Tests

```sh
javac -d out src/Main.java tests/StoreTest.java
java -cp out StoreTest
```

Nine Java in-memory business-logic checks passed, plus HTTP API integration checks and SQLite schema validation using Python's SQLite engine. The full JDBC integration was not executed because Maven and its driver were unavailable in the build environment. Standalone preview uses an independent in-browser mock; it does not run Java or SQLite.

## Scope and safety

Educational prototype only. Not a registered pharmacy, clinical service, prescription system, real ordering service or payment gateway. Names are illustrative generic product names; prices, stock and packaging are fictional. No dosage instructions or medical advice. No customer accounts, personal details, prescription uploads, external requests or real transactions. The pharmacist desk has no authentication or role enforcement; do not expose it publicly. Production use would require regulatory review, professional oversight, access controls, secure storage, audit logs and a real inventory integration. The source contains no machine-specific IP, personal files, passwords or credentials. All artwork is original vector packaging, not real product photographs. No affiliation with any commercial pharmacy brand.
