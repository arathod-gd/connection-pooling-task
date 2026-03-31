package com.example.connectionpooling;

import com.example.connectionpooling.datasource.HikariDataSourceFactory;
import com.example.connectionpooling.datasource.SingleConnectionDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class Main {
    private static final String JDBC_URL = env("APP_DB_URL", "jdbc:postgresql://localhost:5432/pooling_demo");
    private static final String USERNAME = env("APP_DB_USERNAME", "app");
    private static final String PASSWORD = env("APP_DB_PASSWORD", "app");
    private static final int THREAD_COUNT = intEnv("APP_THREAD_COUNT", 5);
    private static final int SLEEP_SECONDS = intEnv("APP_SLEEP_SECONDS", 2);
    private static final int POOL_SIZE = intEnv("APP_POOL_SIZE", 5);

    public static void main(String[] args) {
        System.out.println("Running workload against PostgreSQL");
        System.out.printf(
                "url=%s threads=%d sleepSeconds=%d poolSize=%d%n%n",
                JDBC_URL,
                THREAD_COUNT,
                SLEEP_SECONDS,
                POOL_SIZE
        );

        long singleConnectionTime;
        try (SingleConnectionDataSource dataSource = new SingleConnectionDataSource(JDBC_URL, USERNAME, PASSWORD)) {
            singleConnectionTime = runWorkload("Single connection", dataSource, true);
        }

        System.out.println();

        long hikariTime;
        try (var dataSource = HikariDataSourceFactory.create(JDBC_URL, USERNAME, PASSWORD, POOL_SIZE)) {
            hikariTime = runWorkload("Hikari pool", dataSource, false);
        }

        System.out.println();
        System.out.println("Summary");
        System.out.printf("Single connection: %d ms%n", singleConnectionTime);
        System.out.printf("Hikari pool:       %d ms%n", hikariTime);
    }

    private static long runWorkload(String label, DataSource dataSource, boolean sharedConnection) {
        ExecutorService executorService = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Callable<Void>> tasks = new ArrayList<>();

        for (int i = 1; i <= THREAD_COUNT; i++) {
            int taskNumber = i;
            tasks.add(() -> {
                System.out.printf("%s task %d started%n", label, taskNumber);
                runSleepQuery(dataSource, sharedConnection);
                System.out.printf("%s task %d finished%n", label, taskNumber);
                return null;
            });
        }

        long startedAt = System.nanoTime();

        try {
            List<Future<Void>> futures = executorService.invokeAll(tasks);
            for (Future<Void> future : futures) {
                future.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Workload interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Workload failed", e.getCause());
        } finally {
            executorService.shutdown();
        }

        long durationMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        System.out.printf("%s finished in %d ms%n", label, durationMillis);
        return durationMillis;
    }

    private static void runSleepQuery(DataSource dataSource, boolean sharedConnection) {
        String sql = "SELECT pg_sleep(?)";

        if (sharedConnection) {
            try {
                Connection connection = dataSource.getConnection();
                synchronized (connection) {
                    executeSleepStatement(connection, sql);
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Database query failed", e);
            }
        } else {
            try (Connection connection = dataSource.getConnection()) {
                executeSleepStatement(connection, sql);
            } catch (SQLException e) {
                throw new IllegalStateException("Database query failed", e);
            }
        }
    }

    private static void executeSleepStatement(Connection connection, String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, SLEEP_SECONDS);
            statement.execute();
        }
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static int intEnv(String name, int defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(value);
    }
}
