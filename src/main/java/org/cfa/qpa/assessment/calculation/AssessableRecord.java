package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.cfa.qpa.assessment.domain.PracticeCategory;

/**
 * One employment record that has passed validation and can be calculated.
 *
 * <p>Unassessable records never reach the calculator: they are held separately by
 * the orchestration service so they can still be persisted and explained. That is
 * why every field here is non-null by contract.
 *
 * @param recordRef the applicant's declared reference for this record
 * @param startDate first day of the employment period, inclusive
 * @param effectiveEndDate last day of the period, inclusive; for an ongoing role
 *     (blank End Date) this is the assessment date, resolved before construction
 * @param hoursPerWeek declared weekly hours for the role
 * @param relevantProportion declared relevant fraction, {@code 0.0}–{@code 1.0},
 *     applied before the category weighting
 * @param category the resolved approved practice category
 */
public record AssessableRecord(
    String recordRef,
    LocalDate startDate,
    LocalDate effectiveEndDate,
    BigDecimal hoursPerWeek,
    BigDecimal relevantProportion,
    PracticeCategory category) {

  public AssessableRecord {
    if (recordRef == null || recordRef.isBlank()) {
      throw new IllegalArgumentException("recordRef is required");
    }
    if (startDate == null || effectiveEndDate == null) {
      throw new IllegalArgumentException("startDate and effectiveEndDate are required");
    }
    if (effectiveEndDate.isBefore(startDate)) {
      throw new IllegalArgumentException("effectiveEndDate must not precede startDate");
    }
    if (hoursPerWeek == null || relevantProportion == null || category == null) {
      throw new IllegalArgumentException(
          "hoursPerWeek, relevantProportion and category are required");
    }
  }

  /** Inclusive day count of the employment period; always at least 1. */
  public long inclusiveDays() {
    return java.time.temporal.ChronoUnit.DAYS.between(startDate, effectiveEndDate) + 1;
  }

  /** True when this record's period covers the given day. */
  public boolean covers(LocalDate day) {
    return !day.isBefore(startDate) && !day.isAfter(effectiveEndDate);
  }
}
