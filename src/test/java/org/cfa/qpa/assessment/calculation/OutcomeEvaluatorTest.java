package org.cfa.qpa.assessment.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.domain.PracticeCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Story 4417ed48 — applicant outcome from hours, duration, and relevance.
 *
 * <p>Contributions are supplied directly rather than calculated from records, so
 * each boundary can be hit exactly. Records still carry the dates that determine the
 * practice span.
 */
class OutcomeEvaluatorTest {

  private final OutcomeEvaluator evaluator = new OutcomeEvaluator(new PracticeSpanCalculator());

  /** A record spanning exactly {@code months} whole months from 1 January 2020. */
  private static AssessableRecord spanning(String ref, int months) {
    LocalDate start = LocalDate.of(2020, 1, 1);
    return new AssessableRecord(
        ref,
        start,
        start.plusMonths(months).minusDays(1),
        new BigDecimal("40"),
        BigDecimal.ONE,
        PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);
  }

  private static RecordContribution contribution(
      String ref, String qualifyingHours, PracticeCategory category) {
    return new RecordContribution(
        ref,
        category,
        category.weight(),
        BigDecimal.ONE,
        365,
        new BigDecimal(qualifyingHours),
        new BigDecimal(qualifyingHours),
        new BigDecimal(qualifyingHours),
        false,
        BigDecimal.ZERO);
  }

  @Test
  @DisplayName("AC-1: exactly 3600 hours, exactly 30 months, exactly 50% direct is Qualified")
  void returnsQualifiedAtExactThresholds() {
    List<AssessableRecord> records = List.of(spanning("REC-A", 30));
    List<RecordContribution> contributions =
        List.of(
            contribution("REC-A", "1800", PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING),
            contribution("REC-B", "1800", PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS));

    OutcomeEvaluation evaluation = evaluator.evaluate(records, contributions);

    assertThat(evaluation.outcome()).isEqualTo(AssessmentOutcome.QUALIFIED);
    assertThat(evaluation.qualifyingHours()).isEqualByComparingTo("3600.00");
    assertThat(evaluation.practiceSpanMonths()).isEqualTo(30);
    assertThat(evaluation.directQualifyingHoursProportion()).isEqualByComparingTo("0.500000");
    assertThat(evaluation.hoursShortfall()).isEqualByComparingTo("0.00");
    assertThat(evaluation.monthsShortfall()).isZero();
  }

  @Test
  @DisplayName("AC-2: short duration outranks a sufficient hours total")
  void prioritisesShortDurationOverHours() {
    List<AssessableRecord> records = List.of(spanning("REC-A", 29));
    List<RecordContribution> contributions =
        List.of(contribution("REC-A", "5000", PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING));

    OutcomeEvaluation evaluation = evaluator.evaluate(records, contributions);

    assertThat(evaluation.outcome()).isEqualTo(AssessmentOutcome.SHORT_OF_DURATION);
    assertThat(evaluation.practiceSpanMonths()).isEqualTo(29);
    assertThat(evaluation.monthsShortfall()).isEqualTo(1);
    // The hours requirement was met, so no hours shortfall is reported.
    assertThat(evaluation.hoursShortfall()).isEqualByComparingTo("0.00");
  }

  @Test
  @DisplayName("AC-3: 3120 qualifying hours is Short of hours with a 480-hour shortfall")
  void reportsTheHoursShortfall() {
    List<AssessableRecord> records = List.of(spanning("REC-A", 36));
    List<RecordContribution> contributions =
        List.of(contribution("REC-A", "3120", PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING));

    OutcomeEvaluation evaluation = evaluator.evaluate(records, contributions);

    assertThat(evaluation.outcome()).isEqualTo(AssessmentOutcome.SHORT_OF_HOURS);
    assertThat(evaluation.hoursShortfall()).isEqualByComparingTo("480.00");
  }

  @Test
  @DisplayName("AC-4: hours and duration met but direct work below 50% is Insufficient relevance")
  void identifiesInsufficientRelevance() {
    List<AssessableRecord> records = List.of(spanning("REC-A", 36));
    List<RecordContribution> contributions =
        List.of(
            contribution("REC-A", "1000", PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING),
            contribution("REC-B", "2700", PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS));

    OutcomeEvaluation evaluation = evaluator.evaluate(records, contributions);

    assertThat(evaluation.outcome()).isEqualTo(AssessmentOutcome.INSUFFICIENT_RELEVANCE);
    assertThat(evaluation.qualifyingHours()).isEqualByComparingTo("3700.00");
    // 1000 / 3700 = 0.27027
    assertThat(evaluation.directQualifyingHoursProportion())
        .isEqualByComparingTo("0.270270");
    assertThat(evaluation.directProportionShortfall()).isEqualByComparingTo("0.229730");
  }

  @ParameterizedTest(name = "{0} hours over {1} months at {2} direct is {3}")
  @CsvSource({
    // hours boundary
    "3600, 30, 3600, QUALIFIED",
    "3599, 30, 3599, SHORT_OF_HOURS",
    // duration boundary
    "4000, 30, 4000, QUALIFIED",
    "4000, 29, 4000, SHORT_OF_DURATION",
    // relevance boundary: direct is half of total, then a hair under
    "3600, 30, 1800, QUALIFIED",
    "3600, 30, 1799, INSUFFICIENT_RELEVANCE"
  })
  @DisplayName("boundary values decide each threshold exactly")
  void appliesThresholdBoundaries(
      String totalHours, int months, String directHours, AssessmentOutcome expected) {
    BigDecimal total = new BigDecimal(totalHours);
    BigDecimal direct = new BigDecimal(directHours);

    List<AssessableRecord> records = List.of(spanning("REC-A", months));
    List<RecordContribution> contributions =
        List.of(
            contribution(
                "REC-A", direct.toPlainString(),
                PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING),
            contribution(
                "REC-B",
                total.subtract(direct).toPlainString(),
                PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS));

    assertThat(evaluator.evaluate(records, contributions).outcome()).isEqualTo(expected);
  }

  @Test
  @DisplayName("an applicant with no qualifying hours has no measured direct proportion")
  void reportsNoProportionWhenThereAreNoQualifyingHours() {
    List<AssessableRecord> records = List.of(spanning("REC-A", 36));
    List<RecordContribution> contributions =
        List.of(contribution("REC-A", "0", PracticeCategory.UNRELATED_ACTIVITY));

    OutcomeEvaluation evaluation = evaluator.evaluate(records, contributions);

    // Short of hours, not insufficient relevance: relevance was never measurable.
    assertThat(evaluation.outcome()).isEqualTo(AssessmentOutcome.SHORT_OF_HOURS);
    assertThat(evaluation.directQualifyingHoursProportion()).isNull();
    assertThat(evaluation.hoursShortfall()).isEqualByComparingTo("3600.00");
  }

  @Test
  @DisplayName("concurrent roles do not double-count the practice span")
  void countsOverlappingPeriodsOnce() {
    // Two fully overlapping 30-month roles are still 30 months of practice.
    List<AssessableRecord> records = List.of(spanning("REC-A", 30), spanning("REC-B", 30));
    List<RecordContribution> contributions =
        List.of(contribution("REC-A", "4000", PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING));

    OutcomeEvaluation evaluation = evaluator.evaluate(records, contributions);

    assertThat(evaluation.practiceSpanMonths()).isEqualTo(30);
  }
}
