package org.cfa.qpa.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.cfa.qpa.auth.dto.AuthDtos;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Self-service registration and sign-in for internal users. */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Internal user registration and sign-in")
public class AuthController {

  private final UserService userService;

  public AuthController(UserService userService) {
    this.userService = userService;
  }

  @PostMapping("/register")
  @Operation(summary = "Create an internal user account")
  @ApiResponse(responseCode = "201", description = "Account created")
  @ApiResponse(responseCode = "409", description = "Email already registered")
  @ApiResponse(responseCode = "422", description = "Email or password fails validation")
  public ResponseEntity<AuthDtos.RegisterResponse> register(
      @Valid @RequestBody AuthDtos.RegisterRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(userService.register(request));
  }

  @PostMapping("/login")
  @Operation(summary = "Authenticate and receive a bearer access token")
  @ApiResponse(responseCode = "200", description = "Authenticated")
  @ApiResponse(responseCode = "401", description = "Credentials rejected")
  public ResponseEntity<AuthDtos.LoginResponse> login(
      @Valid @RequestBody AuthDtos.LoginRequest request) {
    return ResponseEntity.ok(userService.login(request));
  }
}
