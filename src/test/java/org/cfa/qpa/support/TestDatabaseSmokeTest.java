package org.cfa.qpa.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

/**
 * Confirms the test harness can run a real PostgreSQL server on this machine.
 *
 * <p>Every persistence test depends on this, so it is asserted directly rather
 * than being diagnosed through the failure of something more complicated.
 */
class TestDatabaseSmokeTest {

  @Test
  void startsPostgresAndReportsItsVersion() throws Exception {
    try (Connection connection = DriverManager.getConnection(TestDatabase.jdbcUrl());
        Statement statement = connection.createStatement();
        ResultSet resultSet = statement.executeQuery("select version()")) {
      assertThat(resultSet.next()).isTrue();
      assertThat(resultSet.getString(1)).contains("PostgreSQL 16");
    }
  }

  @Test
  void providesGenRandomUuidThroughPgcrypto() throws Exception {
    try (Connection connection = DriverManager.getConnection(TestDatabase.jdbcUrl());
        Statement statement = connection.createStatement()) {
      statement.execute("create extension if not exists pgcrypto");
      try (ResultSet resultSet = statement.executeQuery("select gen_random_uuid()")) {
        assertThat(resultSet.next()).isTrue();
        assertThat(resultSet.getString(1)).hasSize(36);
      }
    }
  }
}
