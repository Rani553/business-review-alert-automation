package com.reviewalert;

import org.testcontainers.postgresql.PostgreSQLContainer;

/** One throwaway PostgreSQL for the repository tests. Never the Supabase database. */
public final class PostgresTestSupport {

    public static final String IMAGE = "postgres:16-alpine";

    private PostgresTestSupport() {
    }

    public static PostgreSQLContainer newContainer() {
        return new PostgreSQLContainer(IMAGE);
    }
}
