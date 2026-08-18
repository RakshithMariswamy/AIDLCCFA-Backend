package org.cfa.qpa.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Shared beans and API documentation metadata. */
@Configuration
@OpenAPIDefinition(
    info =
        @Info(
            title = "CFA Qualifying Practice Assessment API",
            version = "1.0.0",
            description =
                "Deterministic assessment of declared qualifying practice for internal "
                    + "Membership Operations users."))
@SecurityScheme(
    name = "bearerAuth",
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT")
public class ApplicationConfig {

  /**
   * The clock used for every "today" decision.
   *
   * <p>Injected rather than called statically so a test can fix the assessment date and
   * assert deterministic results.
   */
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }
}
