package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.springframework.stereotype.Component;

/**
 * Turns one employment record into its qualifying-hours contribution.
 *
 * <p>The order of operations is a business rule, not an implementation detail:
 * period hours are reduced by the declared {@code Relevant Proportion} <em>first</em>
 * and only then by the practice-category weighting. Applying them in the other
 * order would give the same product for these two factors, but the requirement
 * states the sequence explicitly and the intermediate "relevant hours" figure is
 * what an assessor reads back to an applicant.
 *
 * <p>All arithmetic uses {@code BigDecimal} so repeat assessments of identical
 * input produce byte-identical results.
 */
@Component
public class RecordHoursCalculator {

  /**
   * Hours worked over the record's period from its declared weekly hours.
   *
   * <p>A period is measured in inclusive days — a single-day record is one day, not
   * zero — and converted to weeks by dividing by seven. Partial weeks are counted
   * pro rata rather than rounded to whole weeks, so two adjacent records covering
   * one period total the same hours as a single record covering it.
   */
  public BigDecimal periodHours(AssessableRecord record) {
    BigDecimal days = BigDecimal.valueOf(record.inclusiveDays());
    return record
        .hoursPerWeek()
        .multiply(days)
        .divide(AssessmentPolicy.DAYS_PER_WEEK, AssessmentPolicy.MATH_CONTEXT);
  }

  /**
   * Builds the contribution for a record whose credited period hours are already
   * known.
   *
   * <p>{@code creditedPeriodHours} is the record's period hours after the
   * concurrent-role cap has been applied across the applicant's overlapping roles.
   * It is passed in rather than derived here because capping is an applicant-level
   * decision that this record cannot make alone.
   */
  public RecordContribution contribute(AssessableRecord record, BigDecimal creditedPeriodHours) {
    BigDecimal rawPeriodHours = periodHours(record);
    BigDecimal credited = creditedPeriodHours == null ? rawPeriodHours : creditedPeriodHours;

    BigDecimal relevantHours =
        credited.multiply(record.relevantProportion(), AssessmentPolicy.MATH_CONTEXT);
    BigDecimal qualifyingHours =
        relevantHours.multiply(record.category().weight(), AssessmentPolicy.MATH_CONTEXT);

    BigDecimal removed = rawPeriodHours.subtract(credited);
    boolean capped = removed.signum() > 0;

    return new RecordContribution(
        record.recordRef(),
        record.category(),
        record.category().weight(),
        record.relevantProportion(),
        record.inclusiveDays(),
        AssessmentPolicy.scaleHours(rawPeriodHours),
        AssessmentPolicy.scaleHours(credited),
        AssessmentPolicy.scaleHours(qualifyingHours),
        capped,
        AssessmentPolicy.scaleHours(capped ? removed : BigDecimal.ZERO));
  }

  /** Convenience for a record with no concurrent-role reduction. */
  public RecordContribution contribute(AssessableRecord record) {
    return contribute(record, null);
  }
}
