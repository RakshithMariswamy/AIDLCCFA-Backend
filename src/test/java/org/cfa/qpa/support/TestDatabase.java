package org.cfa.qpa.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;

/**
 * A single real PostgreSQL instance shared by every integration test in the JVM.
 *
 * <p>The standards name Testcontainers for database integration tests, but no
 * container runtime is available on the delivery machine. This runs the same
 * PostgreSQL 16 engine from a Maven artifact so Flyway migrations and JPA
 * mappings are still verified against PostgreSQL rather than an in-memory
 * substitute. See docs/DECISIONS.md (DEV-001).
 *
 * <p>Starting the engine costs a few seconds, so it is started once on first use
 * and reused for the whole test run.
 */
public final class TestDatabase {

  private static EmbeddedPostgres instance;

  private TestDatabase() {}

  public static synchronized String jdbcUrl() {
    return start().getJdbcUrl("postgres", "postgres");
  }

  public static synchronized EmbeddedPostgres start() {
    if (instance == null) {
      try {
        instance =
            EmbeddedPostgres.builder()
                // Durability is irrelevant for tests and fsync dominates runtime.
                .setServerConfig("fsync", "off")
                .setServerConfig("full_page_writes", "off")
                .setServerConfig("synchronous_commit", "off")
                .start();
      } catch (IOException e) {
        throw new IllegalStateException("Could not start embedded PostgreSQL", e);
      }
    }
    return instance;
  }
}
