package org.cfa.qpa.common;

/** The supplied credentials were rejected. Maps to 401. */
public class InvalidCredentialsException extends RuntimeException {
  public InvalidCredentialsException(String message) {
    super(message);
  }
}
