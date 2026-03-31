# Connection Pooling Notes

## What connection pooling is

A database connection is expensive to create. The application must open a socket, authenticate, and set up the session with the database.  
Connection pooling keeps a small group of ready-to-use connections in memory so the application can reuse them instead of creating a new connection for every request.

## Why it is needed

- opening a new connection for every operation is slow
- databases support only a limited number of connections
- many application threads may need database access at the same time
- reusing connections improves throughput and response time

## Advantages

- faster than creating connections repeatedly
- better concurrency because multiple threads can get different connections
- central place to configure timeouts, pool size, and connection validation
- reduces overhead on the database server

## Disadvantages

- extra configuration to manage
- wrong pool size can hurt performance
- idle pooled connections still consume database resources
- bugs such as leaked connections can exhaust the pool

## What this project demonstrates

The project runs the same PostgreSQL workload in two ways:

1. `SingleConnectionDataSource`
   It creates one physical JDBC connection, caches it, and returns the same connection on every `getConnection()` call.
2. `HikariCP`
   It manages a pool of connections and can give different connections to different threads.

Each thread runs `SELECT pg_sleep(?)`, which makes PostgreSQL wait for a few seconds. This is useful because the query is simple and the waiting time makes concurrency easy to observe.

## Expected result

If 5 threads each sleep for 2 seconds:

- single connection: about 10 seconds total because all work is forced through one connection
- pool size 5: about 2 seconds total because the queries can run in parallel

The exact numbers can vary slightly, but the pooled version should be much faster.

## Why the single connection is bad

Returning the same JDBC connection to every thread creates a bottleneck.  
Only one database operation can safely use that shared connection at a time, so the threads effectively line up and wait.

## Why the pool is better

With a pool, each thread can borrow its own connection. That allows the database to process several requests at the same time, which is why total runtime drops.

## Suggested discussion points for the mentor

- how pool size should relate to application thread count
- why too many connections can also hurt performance
- what happens when a connection is leaked and not returned to the pool
- why connection pooling belongs in the data access layer instead of being managed manually in every query
