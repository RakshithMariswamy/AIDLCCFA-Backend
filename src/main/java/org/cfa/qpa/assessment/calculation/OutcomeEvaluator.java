package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import java.util.List;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.springframework.stereotype.Component;

/**
 * Decides the applicant-level outcome from the assessed record contributions.
 *
 * <p><b>Precedence.</b> Duration is evaluated before hours, and hours before
 * relevance, as the requirements specify: an applicant 29 months into practice is
 * reported as short of duration however many hours they have accumulated. Reporting
 * the "worst" deficiency instead would tell an applicant to accumulate hours when
 * time is what they actually need.
 *
 * <p>This evaluator only ever returns the four assessable outcomes. {@code INCOMPLETE}
 * and {@code MANUAL_REVIEW} are decided upstream, because they depend on whether the
 * input could be assessed at all rather than on the measures computed here.
 */
@Component
public class OutcomeEvaluator {

  private final PracticeSpanCalculator spanCalculator;

  public OutcomeEvaluator(PracticeSpanCalculator spanCalculator) {
    this.spanCalculator = spanCalculator;
  }

  /**
   * Evaluates the outcome for records that were all assessable.
   *
   * @param records the assessable records, used for the practice span
   * @param contributions the calculated contribution of each of those records
   */
  public OutcomeEvaluation evaluate(
      List<AssessableRecord> records, List<RecordContribution> contributions) {

    BigDecimal qualifyingHours =
        contributions.stream()
            .map(RecordContribution::qualifyingHours)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    BigDecimal directQualifyingHours =
        contributions.stream()
            .filter(RecordContribution::isDirectDecisionMaking)
            .map(RecordContribution::qualifyingHours)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

    int spanMonths = spanCalculator.spanMonths(records);

    // An applicant with no qualifying hours has no meaningful direct proportion;
    // reporting 0 would imply a measured relevance failure that was not measured.
    BigDecimal directProportion =
        qualifyingHours.signum() == 0
            ? null
            : AssessmentPolicy.scaleProportion(
                directQualifyingHours.divide(qualifyingHours, AssessmentPolicy.MATH_CONTEXT));

    boolean meetsHours =
        qualifyingHours.compareTo(AssessmentPolicy.REQUIRED_QUALIFYING_HOURS) >= 0;
    boolean meetsDuration = spanMonths >= AssessmentPolicy.REQUIRED_PRACTICE_SPAN_MONTHS;
    boolean meetsRelevance =
        directProportion != null
            && directProportion.compareTo(AssessmentPolicy.REQUIRED_DIRECT_PROPORTION) >= 0;

    AssessmentOutcome outcome;
    if (!meetsDuration) {
      outcome = AssessmentOutcome.SHORT_OF_DURATION;
    } else if (!meetsHours) {
      outcome = AssessmentOutcome.SHORT_OF_HOURS;
    } else if (!meetsRelevance) {
      outcome = AssessmentOutcome.INSUFFICIENT_RELEVANCE;
    } else {
      outcome = AssessmentOutcome.QUALIFIED;
    }

    return new OutcomeEvaluation(
        outcome,
        AssessmentPolicy.scaleHours(qualifyingHours),
        spanMonths,
        AssessmentPolicy.scaleHours(directQualifyingHours),
        directProportion,
        shortfall(AssessmentPolicy.REQUIRED_QUALIFYING_HOURS, qualifyingHours),
        Math.max(0, AssessmentPolicy.REQUIRED_PRACTICE_SPAN_MONTHS - spanMonths),
        directProportion == null
            ? AssessmentPolicy.scaleProportion(AssessmentPolicy.REQUIRED_DIRECT_PROPORTION)
            : shortfallProportion(AssessmentPolicy.REQUIRED_DIRECT_PROPORTION, directProportion));
  }

  private BigDecimal shortfall(BigDecimal required, BigDecimal actual) {
    BigDecimal difference = required.subtract(actual);
    return AssessmentPolicy.scaleHours(
        difference.signum() > 0 ? difference : BigDecimal.ZERO);
  }

  private BigDecimal shortfallProportion(BigDecimal required, BigDecimal actual) {
    BigDecimal difference = required.subtract(actual);
    return AssessmentPolicy.scaleProportion(
        difference.signum() > 0 ? difference : BigDecimal.ZERO);
  }
}
