package org.cfa.qpa.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Request and response bodies for registration and sign-in. */
public final class AuthDtos {

  private AuthDtos() {}

  /**
   * Registration request.
   *
   * <p>The password rule is a minimum length only. The requirements leave complexity
   * policy open (OQ-09); length is the control with the clearest evidence behind it,
   * and adding unapproved character-class rules would reduce usable entropy without
   * anyone having agreed to it. See docs/DECISIONS.md (ASSUMPTION-07).
   */
  public record RegisterRequest(
      @Schema(example = "assessor@example.org")
          @NotBlank(message = "Email is required.")
          @Email(message = "Email must be a valid email address.")
          @Size(max = 254, message = "Email must be at most 254 characters.")
          String email,
      @Schema(example = "a-long-passphrase-1234")
          @NotBlank(message = "Password is required.")
          @Size(
              min = 12,
              max = 200,
              message = "Password must be between 12 and 200 characters.")
          String password) {}

  public record RegisterResponse(UUID userId, String email, String role, OffsetDateTime createdAt) {}

  public record LoginRequest(
      @NotBlank(message = "Email is required.")
          @Email(message = "Email must be a valid email address.")
          @Size(max = 254)
          String email,
      @NotBlank(message = "Password is required.") String password) {}

  public record LoginResponse(
      String accessToken, String tokenType, Instant expiresAt, UserSummary user) {}

  public record UserSummary(UUID userId, String email, String role) {}
}
