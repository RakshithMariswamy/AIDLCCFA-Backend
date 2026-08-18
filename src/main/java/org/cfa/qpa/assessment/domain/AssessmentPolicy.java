package org.cfa.qpa.assessment.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Fixed thresholds and calculation settings for the qualifying practice rules.
 *
 * <p>These are business constants from the requirements baseline, held in one
 * place so a rule change is a single reviewable edit that moves
 * {@link #CALCULATION_VERSION} with it. Every persisted assessment records the
 * version that produced it, so a later rule change cannot silently alter the
 * meaning of a stored result.
 */
public final class AssessmentPolicy {

  private AssessmentPolicy() {}

  /** Stamped onto every assessment. Increment whenever a rule below changes. */
  public static final String CALCULATION_VERSION = "QPA-2026-01-v1";

  public static final BigDecimal REQUIRED_QUALIFYING_HOURS = new BigDecimal("3600.00");
  public static final int REQUIRED_PRACTICE_SPAN_MONTHS = 30;
  public static final BigDecimal REQUIRED_DIRECT_PROPORTION = new BigDecimal("0.500000");
  public static final BigDecimal CONCURRENT_WEEKLY_HOURS_CAP = new BigDecimal("60.00");

  /**
   * Upper bound for a plausible weekly hours declaration on a single record.
   *
   * <p>The requirements leave "impossible hours" undefined (open question OQ-05).
   * A single role cannot exceed the hours in a week, so 168 is used as the
   * objective limit and anything above it makes the record unassessable rather
   * than being silently clamped. See docs/DECISIONS.md (ASSUMPTION-04).
   */
  public static final BigDecimal MAX_PLAUSIBLE_HOURS_PER_WEEK = new BigDecimal("168.00");

  /**
   * Aggregate weekly hours across concurrent roles above which the declaration is
   * treated as self-contradictory and routed to manual review rather than capped.
   * See docs/DECISIONS.md (ASSUMPTION-06).
   */
  public static final BigDecimal CONTRADICTORY_WEEKLY_HOURS = new BigDecimal("168.00");

  public static final BigDecimal DAYS_PER_WEEK = new BigDecimal("7");

  /** Scale for persisted and reported hour values. */
  public static final int HOURS_SCALE = 2;

  /** Scale for persisted and reported proportion values. */
  public static final int PROPORTION_SCALE = 6;

  /** Scale for intermediate hour arithmetic, wider than the reported scale. */
  public static final int INTERMEDIATE_SCALE = 10;

  public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;

  /** Context for divisions that would otherwise be non-terminating. */
  public static final MathContext MATH_CONTEXT = new MathContext(20, ROUNDING);

  public static BigDecimal scaleHours(BigDecimal value) {
    return value == null ? null : value.setScale(HOURS_SCALE, ROUNDING);
  }

  public static BigDecimal scaleProportion(BigDecimal value) {
    return value == null ? null : value.setScale(PROPORTION_SCALE, ROUNDING);
  }
}
