package org.cfa.qpa.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The single error envelope for every failed request.
 *
 * <p>Messages are written for the person who made the call. Nothing here ever carries
 * a stack trace, a SQL fragment, or a hint about which credential was wrong.
 *
 * @param timestamp when the failure was produced
 * @param status the HTTP status
 * @param code stable machine-readable error code
 * @param message human-readable description
 * @param fieldErrors per-field validation detail; omitted when empty
 * @param correlationId identifier shared with the server log for this request
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(
    OffsetDateTime timestamp,
    int status,
    String code,
    String message,
    List<FieldError> fieldErrors,
    String correlationId) {

  public static ApiError of(int status, String code, String message) {
    return new ApiError(
        OffsetDateTime.now(), status, code, message, List.of(), CorrelationId.current());
  }

  public static ApiError of(
      int status, String code, String message, List<FieldError> fieldErrors) {
    return new ApiError(
        OffsetDateTime.now(), status, code, message, fieldErrors, CorrelationId.current());
  }

  /**
   * Serialises an envelope without a Jackson mapper.
   *
   * <p>Needed by the security filter chain, which produces a response before the
   * message converters are in play.
   */
  public static String asJson(int status, String code, String message) {
    return """
        {"timestamp":"%s","status":%d,"code":"%s","message":"%s","correlationId":"%s"}"""
        .formatted(
            OffsetDateTime.now(),
            status,
            escape(code),
            escape(message),
            escape(CorrelationId.currentOrNew()));
  }

  private static String escape(String value) {
    return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
  }

  /**
   * One field-level validation failure.
   *
   * @param field the request path of the offending field
   * @param code stable code for the rule that failed
   * @param message human-readable description
   */
  public record FieldError(String field, String code, String message) {}

  /** Holds the current request's correlation id for logs and error responses. */
  public static final class CorrelationId {
    private static final ThreadLocal<String> VALUE = new ThreadLocal<>();

    private CorrelationId() {}

    public static void set(String value) {
      VALUE.set(value);
    }

    public static void clear() {
      VALUE.remove();
    }

    public static String current() {
      return VALUE.get();
    }

    public static String currentOrNew() {
      String value = VALUE.get();
      return value != null ? value : UUID.randomUUID().toString();
    }
  }
}
