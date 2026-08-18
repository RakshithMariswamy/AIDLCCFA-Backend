package org.cfa.qpa.common;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Maps every failure to the standard error envelope.
 *
 * <p>The catch-all handler logs the exception and returns a generic message: the
 * detail belongs in the log, correlated by id, not in the response.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> onValidationFailure(MethodArgumentNotValidException e) {
    List<ApiError.FieldError> fieldErrors =
        e.getBindingResult().getFieldErrors().stream()
            .map(
                error ->
                    new ApiError.FieldError(
                        error.getField(),
                        error.getCode() == null ? "INVALID" : error.getCode().toUpperCase(),
                        error.getDefaultMessage()))
            .toList();

    return ResponseEntity.unprocessableEntity()
        .body(
            ApiError.of(
                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                "VALIDATION_ERROR",
                "One or more fields are invalid.",
                fieldErrors));
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ApiError> onConstraintViolation(ConstraintViolationException e) {
    List<ApiError.FieldError> fieldErrors =
        e.getConstraintViolations().stream()
            .map(
                violation ->
                    new ApiError.FieldError(
                        violation.getPropertyPath().toString(),
                        "INVALID",
                        violation.getMessage()))
            .toList();

    return ResponseEntity.unprocessableEntity()
        .body(
            ApiError.of(
                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                "VALIDATION_ERROR",
                "One or more fields are invalid.",
                fieldErrors));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiError> onUnreadableBody(HttpMessageNotReadableException e) {
    log.debug("Unreadable request body: {}", e.getMessage());
    return ResponseEntity.badRequest()
        .body(
            ApiError.of(
                HttpStatus.BAD_REQUEST.value(),
                "MALFORMED_REQUEST",
                "The request body could not be read as JSON."));
  }

  @ExceptionHandler({
    MethodArgumentTypeMismatchException.class,
    MissingServletRequestParameterException.class,
    IllegalArgumentException.class
  })
  public ResponseEntity<ApiError> onBadParameter(Exception e) {
    return ResponseEntity.badRequest()
        .body(
            ApiError.of(
                HttpStatus.BAD_REQUEST.value(),
                "INVALID_PARAMETER",
                "A request parameter was missing or of the wrong type."));
  }

  @ExceptionHandler(MissingServletRequestPartException.class)
  public ResponseEntity<ApiError> onMissingFilePart(MissingServletRequestPartException e) {
    return ResponseEntity.badRequest()
        .body(
            ApiError.of(
                HttpStatus.BAD_REQUEST.value(),
                "MISSING_FILE",
                "A workbook file must be supplied in the \"file\" field."));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiError> onUploadTooLarge(MaxUploadSizeExceededException e) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(
            ApiError.of(
                HttpStatus.PAYLOAD_TOO_LARGE.value(),
                "UPLOAD_TOO_LARGE",
                "The uploaded workbook exceeds the configured size limit."));
  }

  @ExceptionHandler(WorkbookRejectedException.class)
  public ResponseEntity<ApiError> onWorkbookRejected(WorkbookRejectedException e) {
    return ResponseEntity.unprocessableEntity()
        .body(
            ApiError.of(
                HttpStatus.UNPROCESSABLE_ENTITY.value(), "WORKBOOK_REJECTED", e.getMessage()));
  }

  @ExceptionHandler(DuplicateEmailException.class)
  public ResponseEntity<ApiError> onDuplicateEmail(DuplicateEmailException e) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiError.of(HttpStatus.CONFLICT.value(), "EMAIL_ALREADY_REGISTERED", e.getMessage()));
  }

  @ExceptionHandler(InvalidCredentialsException.class)
  public ResponseEntity<ApiError> onInvalidCredentials(InvalidCredentialsException e) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(
            ApiError.of(
                HttpStatus.UNAUTHORIZED.value(), "INVALID_CREDENTIALS", e.getMessage()));
  }

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ApiError> onNotFound(ResourceNotFoundException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiError.of(HttpStatus.NOT_FOUND.value(), "NOT_FOUND", e.getMessage()));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> onUnexpectedFailure(Exception e) {
    log.error("Unhandled failure serving request", e);
    return ResponseEntity.internalServerError()
        .body(
            ApiError.of(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "INTERNAL_ERROR",
                "The request could not be completed. Quote the correlation id when "
                    + "reporting this."));
  }
}
