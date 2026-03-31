# Connection Pooling Task

This project compares:

- a custom `DataSource` that always returns the same cached JDBC connection
- a HikariCP connection pool that can hand out multiple connections

## Run

```bash
docker compose up -d
mvn compile exec:java
```

By default the app connects to PostgreSQL at `jdbc:postgresql://localhost:5432/pooling_demo`.

## Environment variables

You can override the defaults with:

```bash
APP_DB_URL=jdbc:postgresql://localhost:5432/pooling_demo
APP_DB_USERNAME=app
APP_DB_PASSWORD=app
APP_THREAD_COUNT=5
APP_SLEEP_SECONDS=2
APP_POOL_SIZE=5
```

## What the app does

- starts several threads
- each thread runs `SELECT pg_sleep(?)`
- measures total time for:
  - one shared connection
  - a real connection pool

The expectation is simple:

- single connection: tasks mostly wait one after another
- pool: tasks can run in parallel if the pool is large enough
