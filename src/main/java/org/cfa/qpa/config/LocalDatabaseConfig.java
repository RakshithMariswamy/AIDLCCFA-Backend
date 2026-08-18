package org.cfa.qpa.config;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

/**
 * Runs PostgreSQL in-process for local development.
 *
 * <p>Only active under the {@code local} profile. A developer or a demo environment can
 * then start the API with no database to install, while every other environment uses the
 * ordinary configured datasource. The engine is real PostgreSQL 16, so Flyway migrations
 * and SQL behaviour match a deployed environment rather than approximating it.
 *
 * <p><b>Data is not durable.</b> The data directory is temporary and discarded when the
 * process exits. This profile must never be used for anything that needs to be kept.
 */
@Configuration
@Profile("local")
@ConditionalOnProperty(name = "qpa.local.embedded-database", havingValue = "true", matchIfMissing = true)
public class LocalDatabaseConfig {

  private static final Logger log = LoggerFactory.getLogger(LocalDatabaseConfig.class);

  /**
   * Starts the server and returns its datasource.
   *
   * <p>Registered as a bean with a destroy method so the server is stopped with the
   * application context instead of being left running after shutdown.
   */
  @Bean(destroyMethod = "close")
  public EmbeddedPostgres embeddedPostgres(@Value("${qpa.local.database-port:0}") int port)
      throws IOException {
    log.warn(
        "Starting an in-process PostgreSQL server for the 'local' profile. "
            + "Data is temporary and will be discarded on shutdown.");

    EmbeddedPostgres.Builder builder =
        EmbeddedPostgres.builder()
            .setServerConfig("fsync", "off")
            .setServerConfig("synchronous_commit", "off");
    if (port > 0) {
      builder.setPort(port);
    }

    EmbeddedPostgres postgres = builder.start();
    log.info("Local PostgreSQL listening on port {}", postgres.getPort());
    return postgres;
  }

  @Bean
  @Primary
  public DataSource localDataSource(EmbeddedPostgres postgres) {
    return postgres.getPostgresDatabase();
  }
}
