package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import org.cfa.qpa.assessment.domain.PracticeCategory;

/**
 * What one employment record contributed to the applicant's assessment.
 *
 * <p>This is the audit trail for a result: it keeps the declared inputs, the
 * weighting that was applied, and the hours before and after the concurrent-role
 * cap, so an assessor can explain any figure back to the applicant. Records that
 * contribute nothing — {@code UNRELATED_ACTIVITY}, or hours removed entirely by
 * capping — still appear here with zero qualifying hours rather than being
 * dropped.
 *
 * @param recordRef the applicant's declared reference for this record
 * @param category the resolved practice category
 * @param categoryWeight the weight applied for that category
 * @param relevantProportion the declared relevant fraction that was applied first
 * @param periodDays inclusive day count of the employment period
 * @param rawPeriodHours hours over the period from the declared weekly hours,
 *     before any concurrent-role capping
 * @param creditedPeriodHours hours remaining after concurrent-role capping
 * @param qualifyingHours {@code creditedPeriodHours × relevantProportion ×
 *     categoryWeight}, the record's contribution to the applicant total
 * @param concurrencyCapped whether the 60-hour cap removed any hours here
 * @param cappedHoursRemoved period hours removed by capping; zero when not capped
 */
public record RecordContribution(
    String recordRef,
    PracticeCategory category,
    BigDecimal categoryWeight,
    BigDecimal relevantProportion,
    long periodDays,
    BigDecimal rawPeriodHours,
    BigDecimal creditedPeriodHours,
    BigDecimal qualifyingHours,
    boolean concurrencyCapped,
    BigDecimal cappedHoursRemoved) {

  /** True when this record counts towards the direct-relevance threshold. */
  public boolean isDirectDecisionMaking() {
    return category != null && category.isDirectDecisionMaking();
  }
}
