package org.cfa.qpa.assessment.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.cfa.qpa.assessment.domain.PracticeCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Whole-month practice span over merged employment periods. */
class PracticeSpanCalculatorTest {

  private final PracticeSpanCalculator calculator = new PracticeSpanCalculator();

  private static AssessableRecord record(String ref, String start, String end) {
    return new AssessableRecord(
        ref,
        LocalDate.parse(start),
        LocalDate.parse(end),
        new BigDecimal("40"),
        BigDecimal.ONE,
        PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);
  }

  @Test
  @DisplayName("a period ending the day before its anniversary is a whole month count")
  void countsWholeMonthsInclusively() {
    // 1 Jan 2023 to 30 Jun 2025 inclusive is 30 months.
    assertThat(calculator.spanMonths(List.of(record("REC-A", "2023-01-01", "2025-06-30"))))
        .isEqualTo(30);
  }

  @Test
  @DisplayName("a part-month is truncated, not rounded up")
  void truncatesPartMonths() {
    // 1 Jan to 30 Jan inclusive is 29 days: no whole month.
    assertThat(calculator.spanMonths(List.of(record("REC-A", "2024-01-01", "2024-01-30"))))
        .isZero();
    // 1 Jan to 31 Jan inclusive is exactly one month.
    assertThat(calculator.spanMonths(List.of(record("REC-A", "2024-01-01", "2024-01-31"))))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("gaps between roles do not count as practice")
  void excludesGaps() {
    // 6 months, a 12-month gap, then 6 months = 12 months of practice.
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2020-01-01", "2020-06-30"),
            record("REC-B", "2021-07-01", "2021-12-31"));

    assertThat(calculator.spanMonths(records)).isEqualTo(12);
  }

  @Test
  @DisplayName("overlapping roles count once")
  void mergesOverlappingPeriods() {
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2020-01-01", "2021-12-31"),
            record("REC-B", "2020-06-01", "2020-12-31"));

    assertThat(calculator.spanMonths(records)).isEqualTo(24);
    assertThat(calculator.mergedPeriods(records)).hasSize(1);
  }

  @Test
  @DisplayName("abutting roles are continuous practice")
  void mergesAdjacentPeriods() {
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2020-01-01", "2020-01-31"),
            record("REC-B", "2020-02-01", "2020-02-29"));

    assertThat(calculator.mergedPeriods(records)).hasSize(1);
    assertThat(calculator.spanMonths(records)).isEqualTo(2);
  }

  @Test
  @DisplayName("periods are merged regardless of declaration order")
  void isOrderIndependent() {
    List<AssessableRecord> forward =
        List.of(
            record("REC-A", "2020-01-01", "2020-06-30"),
            record("REC-B", "2020-04-01", "2020-12-31"));
    List<AssessableRecord> reversed =
        List.of(
            record("REC-B", "2020-04-01", "2020-12-31"),
            record("REC-A", "2020-01-01", "2020-06-30"));

    assertThat(calculator.spanMonths(forward)).isEqualTo(calculator.spanMonths(reversed));
    assertThat(calculator.spanMonths(forward)).isEqualTo(12);
  }

  @Test
  @DisplayName("a record fully contained in another does not extend the span")
  void handlesContainedPeriods() {
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2020-01-01", "2022-12-31"),
            record("REC-B", "2021-01-01", "2021-06-30"));

    assertThat(calculator.spanMonths(records)).isEqualTo(36);
  }

  @Test
  @DisplayName("no records is a zero span")
  void handlesNoRecords() {
    assertThat(calculator.spanMonths(List.of())).isZero();
    assertThat(calculator.mergedPeriods(List.of())).isEmpty();
  }

  @Test
  @DisplayName("unrelated activity does not extend the practice span")
  void excludesUnrelatedActivityFromTheSpan() {
    AssessableRecord practice = record("REC-A", "2020-01-01", "2021-12-31");
    AssessableRecord unrelated =
        new AssessableRecord(
            "REC-B",
            LocalDate.parse("2022-01-01"),
            LocalDate.parse("2025-12-31"),
            new BigDecimal("40"),
            BigDecimal.ONE,
            PracticeCategory.UNRELATED_ACTIVITY);

    // Only the 24 months of genuine practice count, not the 48 months of unrelated work.
    assertThat(calculator.spanMonths(List.of(practice, unrelated))).isEqualTo(24);
    assertThat(calculator.mergedPeriods(List.of(practice, unrelated))).hasSize(1);
  }

  @Test
  @DisplayName("an applicant with only unrelated activity has a zero span")
  void returnsZeroSpanForOnlyUnrelatedActivity() {
    AssessableRecord unrelated =
        new AssessableRecord(
            "REC-B",
            LocalDate.parse("2020-01-01"),
            LocalDate.parse("2025-12-31"),
            new BigDecimal("40"),
            BigDecimal.ONE,
            PracticeCategory.UNRELATED_ACTIVITY);

    assertThat(calculator.spanMonths(List.of(unrelated))).isZero();
  }

  @Test
  @DisplayName("academic and support categories do count towards the span")
  void includesEveryWeightedCategory() {
    AssessableRecord academic =
        new AssessableRecord(
            "REC-C",
            LocalDate.parse("2020-01-01"),
            LocalDate.parse("2021-12-31"),
            new BigDecimal("40"),
            BigDecimal.ONE,
            PracticeCategory.ACADEMIC_TEACHING_AND_RESEARCH);

    assertThat(calculator.spanMonths(List.of(academic))).isEqualTo(24);
  }

  @Test
  @DisplayName("a leap day inside a period does not change the whole-month count")
  void handlesLeapYears() {
    assertThat(calculator.spanMonths(List.of(record("REC-A", "2024-01-01", "2024-03-31"))))
        .isEqualTo(3);
  }
}
