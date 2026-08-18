package org.cfa.qpa.common;

/** The requested resource does not exist, or the caller may not see it. Maps to 404. */
public class ResourceNotFoundException extends RuntimeException {
  public ResourceNotFoundException(String message) {
    super(message);
  }
}
