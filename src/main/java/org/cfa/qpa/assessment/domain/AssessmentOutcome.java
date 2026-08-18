package org.cfa.qpa.assessment.domain;

/**
 * The six required applicant-level outcomes.
 *
 * <p>The declaration order is the outcome precedence order, highest priority
 * first, and {@link #precedence()} depends on it. {@code MANUAL_REVIEW} and
 * {@code INCOMPLETE} both outrank every deficiency outcome so that an applicant
 * whose data cannot be assessed is never reported as failing the requirement.
 */
public enum AssessmentOutcome {
  /** Contradictory or ambiguous information a human must resolve. */
  MANUAL_REVIEW,
  /** At least one record could not be assessed. */
  INCOMPLETE,
  /** Practice span is below the required number of months. */
  SHORT_OF_DURATION,
  /** Qualifying hours are below the required total. */
  SHORT_OF_HOURS,
  /** Direct decision-making work is below the required proportion. */
  INSUFFICIENT_RELEVANCE,
  /** Every requirement is met. */
  QUALIFIED;

  /** Lower is higher priority. */
  public int precedence() {
    return ordinal();
  }

  /** True for the two outcomes that mean "not assessed" rather than "did not qualify". */
  public boolean isUnassessed() {
    return this == MANUAL_REVIEW || this == INCOMPLETE;
  }

  public String label() {
    return switch (this) {
      case MANUAL_REVIEW -> "Manual review";
      case INCOMPLETE -> "Incomplete";
      case SHORT_OF_DURATION -> "Short of duration";
      case SHORT_OF_HOURS -> "Short of hours";
      case INSUFFICIENT_RELEVANCE -> "Insufficient relevance";
      case QUALIFIED -> "Qualified";
    };
  }
}
