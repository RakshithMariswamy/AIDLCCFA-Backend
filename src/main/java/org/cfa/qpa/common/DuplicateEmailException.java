package org.cfa.qpa.common;

/** The email address is already registered. Maps to 409. */
public class DuplicateEmailException extends RuntimeException {
  public DuplicateEmailException(String message) {
    super(message);
  }
}
