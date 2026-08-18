package org.cfa.qpa.assessment.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.cfa.qpa.assessment.domain.PracticeCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Story 486d8c3f — each employment record's qualifying hours.
 *
 * <p>Scenario coverage: relevance applied before category weighting (AC-1),
 * unrelated activity retained at zero (AC-2), and direct decision-making counted
 * in full (AC-3), plus all four weights and the boundary shapes of a period.
 */
class RecordHoursCalculatorTest {

  private final RecordHoursCalculator calculator = new RecordHoursCalculator();

  private static AssessableRecord record(
      String ref, LocalDate start, LocalDate end, String hours, String proportion,
      PracticeCategory category) {
    return new AssessableRecord(
        ref, start, end, new BigDecimal(hours), new BigDecimal(proportion), category);
  }

  @Test
  @DisplayName("AC-1: relevance is applied first, then the category weighting")
  void appliesRelevanceThenCategoryWeighting() {
    // 28 inclusive days = exactly 4 weeks, so period hours are 40 * 4 = 160.
    AssessableRecord subject =
        record(
            "REC-1",
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2024, 1, 28),
            "40",
            "0.75",
            PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS);

    RecordContribution contribution = calculator.contribute(subject);

    assertThat(contribution.rawPeriodHours()).isEqualByComparingTo("160.00");
    // 160 * 0.75 = 120 relevant hours; 120 * three fifths = 72.
    assertThat(contribution.qualifyingHours()).isEqualByComparingTo("72.00");
    assertThat(contribution.categoryWeight()).isEqualByComparingTo("0.600");
    assertThat(contribution.relevantProportion()).isEqualByComparingTo("0.75");
  }

  @Test
  @DisplayName("AC-2: an unrelated-activity record is retained with zero qualifying hours")
  void retainsUnrelatedActivityWithZeroQualifyingHours() {
    AssessableRecord subject =
        record(
            "REC-2",
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2024, 12, 31),
            "37.5",
            "1.0",
            PracticeCategory.UNRELATED_ACTIVITY);

    RecordContribution contribution = calculator.contribute(subject);

    assertThat(contribution.recordRef()).isEqualTo("REC-2");
    assertThat(contribution.qualifyingHours()).isEqualByComparingTo("0.00");
    // The declared hours are still visible for explanation.
    assertThat(contribution.rawPeriodHours()).isGreaterThan(BigDecimal.ZERO);
    assertThat(contribution.categoryWeight()).isEqualByComparingTo("0.000");
  }

  @Test
  @DisplayName("AC-3: direct decision-making at full relevance counts its whole period")
  void countsDirectDecisionMakingInFull() {
    AssessableRecord subject =
        record(
            "REC-3",
            LocalDate.of(2023, 1, 1),
            LocalDate.of(2023, 12, 31),
            "40",
            "1",
            PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);

    RecordContribution contribution = calculator.contribute(subject);

    assertThat(contribution.categoryWeight()).isEqualByComparingTo("1.000");
    assertThat(contribution.qualifyingHours())
        .isEqualByComparingTo(contribution.rawPeriodHours());
    assertThat(contribution.isDirectDecisionMaking()).isTrue();
  }

  @ParameterizedTest(name = "{0} weights at {1}")
  @CsvSource({
    "DIRECT_INVESTMENT_DECISION_MAKING, 1.000, 160.00",
    "INVESTMENT_SUPPORT_AND_ANALYSIS,   0.600,  96.00",
    "ACADEMIC_TEACHING_AND_RESEARCH,    0.400,  64.00",
    "UNRELATED_ACTIVITY,                0.000,   0.00"
  })
  @DisplayName("all four approved category weights are applied exactly")
  void appliesEveryApprovedCategoryWeight(
      PracticeCategory category, BigDecimal expectedWeight, BigDecimal expectedQualifyingHours) {
    AssessableRecord subject =
        record(
            "REC-W",
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2024, 1, 28),
            "40",
            "1.0",
            category);

    RecordContribution contribution = calculator.contribute(subject);

    assertThat(contribution.categoryWeight()).isEqualByComparingTo(expectedWeight);
    assertThat(contribution.qualifyingHours()).isEqualByComparingTo(expectedQualifyingHours);
  }

  @Test
  @DisplayName("a single-day record counts one day, not zero")
  void countsASingleDayPeriodAsOneDay() {
    AssessableRecord subject =
        record(
            "REC-4",
            LocalDate.of(2024, 5, 6),
            LocalDate.of(2024, 5, 6),
            "70",
            "1.0",
            PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);

    RecordContribution contribution = calculator.contribute(subject);

    assertThat(contribution.periodDays()).isEqualTo(1);
    // 70 hours per week over one day = 10 hours.
    assertThat(contribution.rawPeriodHours()).isEqualByComparingTo("10.00");
  }

  @Test
  @DisplayName("zero relevant proportion yields no qualifying hours but keeps the record")
  void keepsRecordWithZeroRelevantProportion() {
    AssessableRecord subject =
        record(
            "REC-5",
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2024, 1, 28),
            "40",
            "0",
            PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);

    RecordContribution contribution = calculator.contribute(subject);

    assertThat(contribution.qualifyingHours()).isEqualByComparingTo("0.00");
    assertThat(contribution.rawPeriodHours()).isEqualByComparingTo("160.00");
  }

  @Test
  @DisplayName("capped credited hours reduce qualifying hours and are reported as removed")
  void reportsHoursRemovedByCapping() {
    AssessableRecord subject =
        record(
            "REC-6",
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2024, 1, 28),
            "40",
            "1.0",
            PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);

    // The applicant-level cap allowed only 120 of the record's 160 period hours.
    RecordContribution contribution = calculator.contribute(subject, new BigDecimal("120"));

    assertThat(contribution.rawPeriodHours()).isEqualByComparingTo("160.00");
    assertThat(contribution.creditedPeriodHours()).isEqualByComparingTo("120.00");
    assertThat(contribution.qualifyingHours()).isEqualByComparingTo("120.00");
    assertThat(contribution.concurrencyCapped()).isTrue();
    assertThat(contribution.cappedHoursRemoved()).isEqualByComparingTo("40.00");
  }

  @Test
  @DisplayName("uncapped records report no removed hours")
  void reportsNoRemovedHoursWhenUncapped() {
    AssessableRecord subject =
        record(
            "REC-7",
            LocalDate.of(2024, 1, 1),
            LocalDate.of(2024, 1, 28),
            "40",
            "1.0",
            PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);

    RecordContribution contribution = calculator.contribute(subject);

    assertThat(contribution.concurrencyCapped()).isFalse();
    assertThat(contribution.cappedHoursRemoved()).isEqualByComparingTo("0.00");
  }

  @Test
  @DisplayName("identical input produces identical output on repeat calculation")
  void isDeterministic() {
    AssessableRecord subject =
        record(
            "REC-8",
            LocalDate.of(2021, 3, 15),
            LocalDate.of(2024, 8, 2),
            "37.5",
            "0.8333",
            PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS);

    RecordContribution first = calculator.contribute(subject);
    RecordContribution second = calculator.contribute(subject);

    assertThat(first).isEqualTo(second);
    assertThat(first.qualifyingHours().toPlainString())
        .isEqualTo(second.qualifyingHours().toPlainString());
  }
}
