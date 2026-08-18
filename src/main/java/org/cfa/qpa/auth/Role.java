package org.cfa.qpa.auth;

/**
 * The single role and its permissions.
 *
 * <p>Phase 1 has one role by design: the requirements do not define a permissions
 * hierarchy, and inventing one would create authorisation behaviour nobody approved.
 * Permissions are named individually so endpoint annotations read as intent rather
 * than as a role check, which is what allows a second role to be added later without
 * revisiting every controller.
 */
public final class Role {

  private Role() {}

  public static final String INTERNAL_USER = "INTERNAL_USER";

  public static final String ASSESSMENT_CREATE = "ASSESSMENT_CREATE";
  public static final String BULK_ASSESSMENT_CREATE = "BULK_ASSESSMENT_CREATE";
  public static final String ASSESSMENT_HISTORY_READ = "ASSESSMENT_HISTORY_READ";

  /** Authorities granted to {@link #INTERNAL_USER}. */
  public static java.util.List<String> authoritiesFor(String role) {
    if (INTERNAL_USER.equals(role)) {
      return java.util.List.of(
          ASSESSMENT_CREATE, BULK_ASSESSMENT_CREATE, ASSESSMENT_HISTORY_READ);
    }
    return java.util.List.of();
  }
}
