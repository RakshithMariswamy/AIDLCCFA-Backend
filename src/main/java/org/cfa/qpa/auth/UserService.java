package org.cfa.qpa.auth;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;
import org.cfa.qpa.auth.dto.AuthDtos;
import org.cfa.qpa.common.DuplicateEmailException;
import org.cfa.qpa.common.InvalidCredentialsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registration and credential verification. */
@Service
public class UserService {

  private static final Logger log = LoggerFactory.getLogger(UserService.class);

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;

  public UserService(
      UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
  }

  /**
   * Creates an internal account.
   *
   * @throws DuplicateEmailException when the email is already registered
   */
  @Transactional
  public AuthDtos.RegisterResponse register(AuthDtos.RegisterRequest request) {
    String email = normaliseEmail(request.email());

    if (userRepository.existsByEmail(email)) {
      // Registration is a self-service form the user can see, so telling them the
      // address is taken is the helpful answer and reveals nothing they cannot
      // discover by trying to sign in.
      throw new DuplicateEmailException("That email address is already registered.");
    }

    User user =
        userRepository.save(
            new User(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                OffsetDateTime.now()));

    log.info("Registered internal user {}", user.getUserId());
    return new AuthDtos.RegisterResponse(
        user.getUserId(), user.getEmail(), user.getRole(), user.getCreatedAt());
  }

  /**
   * Verifies credentials and issues an access token.
   *
   * @throws InvalidCredentialsException when either the email or the password is wrong
   */
  @Transactional(readOnly = true)
  public AuthDtos.LoginResponse login(AuthDtos.LoginRequest request) {
    String email = normaliseEmail(request.email());

    User user =
        userRepository
            .findByEmail(email)
            .orElseThrow(
                () -> {
                  // Hash a throwaway value so a missing account and a wrong password
                  // take comparable time and cannot be told apart by timing.
                  passwordEncoder.encode(request.password());
                  return credentialsRejected();
                });

    if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
      throw credentialsRejected();
    }

    JwtService.IssuedToken token = jwtService.issue(user);
    log.info("Issued access token for user {}", user.getUserId());

    return new AuthDtos.LoginResponse(
        token.token(),
        "Bearer",
        token.expiresAt(),
        new AuthDtos.UserSummary(user.getUserId(), user.getEmail(), user.getRole()));
  }

  /** One message for every credential failure: never reveal which value was wrong. */
  private InvalidCredentialsException credentialsRejected() {
    return new InvalidCredentialsException("Email address or password is incorrect.");
  }

  private String normaliseEmail(String email) {
    return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
  }
}
