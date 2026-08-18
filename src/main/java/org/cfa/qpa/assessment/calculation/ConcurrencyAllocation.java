package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The result of applying the 60-hour concurrent-role cap across an applicant's
 * records.
 *
 * @param creditedPeriodHoursByRecordRef credited period hours for each record after
 *     capping, keyed by {@code Record Ref}
 * @param cappedRecordRefs records that lost hours to the cap, in declaration order
 * @param cappedPeriods the date ranges in which capping was applied, for explanation
 * @param contradictory true when aggregate declared weekly hours in some period are
 *     physically impossible rather than merely above the cap, which routes the
 *     applicant to manual review instead of being silently capped
 * @param contradictoryPeriods the date ranges that triggered {@code contradictory}
 */
public record ConcurrencyAllocation(
    Map<String, BigDecimal> creditedPeriodHoursByRecordRef,
    Set<String> cappedRecordRefs,
    List<CappedPeriod> cappedPeriods,
    boolean contradictory,
    List<CappedPeriod> contradictoryPeriods) {

  /** True when the cap removed hours from at least one record. */
  public boolean capApplied() {
    return !cappedRecordRefs.isEmpty();
  }

  /**
   * A period in which concurrent declared hours exceeded a limit.
   *
   * @param from first day of the period, inclusive
   * @param to last day of the period, inclusive
   * @param declaredWeeklyHours aggregate declared weekly hours across active records
   * @param recordRefs the records active in the period
   */
  public record CappedPeriod(
      LocalDate from, LocalDate to, BigDecimal declaredWeeklyHours, List<String> recordRefs) {}
}
