package org.cfa.qpa.assessment.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.cfa.qpa.assessment.domain.PracticeCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Story 6a22fd10 — concurrent employment capped at 60 hours per week.
 *
 * <p>Covers the acceptance criteria (exactly 60 credited in full, above 60 capped,
 * capping explained and attributed) plus non-overlapping roles, multiple
 * overlapping roles, partial overlap, and adjacency.
 */
class ConcurrencyCapAllocatorTest {

  private final ConcurrencyCapAllocator allocator = new ConcurrencyCapAllocator();

  private static AssessableRecord record(String ref, String start, String end, String hours) {
    return new AssessableRecord(
        ref,
        LocalDate.parse(start),
        LocalDate.parse(end),
        new BigDecimal(hours),
        BigDecimal.ONE,
        PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING);
  }

  @Test
  @DisplayName("AC-1: two overlapping roles totalling exactly 60 hours are credited in full")
  void creditsConcurrentRolesAtExactlyTheCap() {
    // Identical 4-week periods: 40 + 20 = exactly 60 declared weekly hours.
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-01-28", "40"),
            record("REC-B", "2024-01-01", "2024-01-28", "20"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.capApplied()).isFalse();
    assertThat(allocation.cappedRecordRefs()).isEmpty();
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-A"))
        .isEqualByComparingTo("160");
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-B"))
        .isEqualByComparingTo("80");
  }

  @Test
  @DisplayName("AC-2: overlapping roles above 60 hours credit no more than 60 per week")
  void capsExcessConcurrentPractice() {
    // 40 + 40 = 80 declared weekly hours over the same 4 weeks.
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-01-28", "40"),
            record("REC-B", "2024-01-01", "2024-01-28", "40"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.capApplied()).isTrue();
    BigDecimal total =
        allocation.creditedPeriodHoursByRecordRef().values().stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    // 60 hours per week over 4 weeks.
    assertThat(total).isEqualByComparingTo("240");
    // Pro rata: each declared half the total, so each keeps half the cap.
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-A"))
        .isEqualByComparingTo("120");
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-B"))
        .isEqualByComparingTo("120");
  }

  @Test
  @DisplayName("AC-3: capping identifies the affected records and periods")
  void explainsAppliedCapping() {
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-03-31", "40"),
            record("REC-B", "2024-02-01", "2024-02-29", "35"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.capApplied()).isTrue();
    assertThat(allocation.cappedRecordRefs()).containsExactlyInAnyOrder("REC-A", "REC-B");
    assertThat(allocation.cappedPeriods()).hasSize(1);
    ConcurrencyAllocation.CappedPeriod period = allocation.cappedPeriods().get(0);
    assertThat(period.from()).isEqualTo(LocalDate.of(2024, 2, 1));
    assertThat(period.to()).isEqualTo(LocalDate.of(2024, 2, 29));
    assertThat(period.declaredWeeklyHours()).isEqualByComparingTo("75.00");
    assertThat(period.recordRefs()).containsExactlyInAnyOrder("REC-A", "REC-B");
  }

  @Test
  @DisplayName("non-overlapping roles are never capped even when each is near the limit")
  void doesNotCapSequentialRoles() {
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-01-28", "55"),
            record("REC-B", "2024-01-29", "2024-02-25", "55"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.capApplied()).isFalse();
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-A"))
        .isEqualByComparingTo("220");
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-B"))
        .isEqualByComparingTo("220");
  }

  @Test
  @DisplayName("only the overlapping portion of a longer role is reduced")
  void capsOnlyTheOverlappingSegment() {
    // REC-A runs 8 weeks at 40h; REC-B overlaps only weeks 1-4 at 40h.
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-02-25", "40"),
            record("REC-B", "2024-01-01", "2024-01-28", "40"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.capApplied()).isTrue();
    // REC-A: 4 weeks capped to 30h/wk (=120) + 4 uncapped weeks at 40h (=160).
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-A"))
        .isEqualByComparingTo("280");
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-B"))
        .isEqualByComparingTo("120");
  }

  @Test
  @DisplayName("three overlapping roles are each reduced pro rata to their declared hours")
  void allocatesProRataAcrossThreeRoles() {
    // 60 + 30 + 30 = 120 declared; the cap keeps half of each.
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-01-07", "60"),
            record("REC-B", "2024-01-01", "2024-01-07", "30"),
            record("REC-C", "2024-01-01", "2024-01-07", "30"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-A"))
        .isEqualByComparingTo("30");
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-B"))
        .isEqualByComparingTo("15");
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-C"))
        .isEqualByComparingTo("15");
    BigDecimal total =
        allocation.creditedPeriodHoursByRecordRef().values().stream()
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(total).isEqualByComparingTo("60");
  }

  @Test
  @DisplayName("a role ending the day before another begins does not overlap it")
  void treatsAdjacentPeriodsAsSequential() {
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-01-31", "40"),
            record("REC-B", "2024-02-01", "2024-02-29", "40"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.capApplied()).isFalse();
    assertThat(allocation.cappedPeriods()).isEmpty();
  }

  @Test
  @DisplayName("a single role above the cap on its own is capped")
  void capsASingleExcessiveRole() {
    List<AssessableRecord> records = List.of(record("REC-A", "2024-01-01", "2024-01-07", "80"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.capApplied()).isTrue();
    assertThat(allocation.creditedPeriodHoursByRecordRef().get("REC-A"))
        .isEqualByComparingTo("60");
  }

  @Test
  @DisplayName("physically impossible aggregate hours are contradictory, not capped")
  void flagsImpossibleAggregateHoursAsContradictory() {
    // 100 + 100 = 200 declared weekly hours: more hours than a week contains.
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2024-01-01", "2024-01-07", "100"),
            record("REC-B", "2024-01-01", "2024-01-07", "100"));

    ConcurrencyAllocation allocation = allocator.allocate(records);

    assertThat(allocation.contradictory()).isTrue();
    assertThat(allocation.contradictoryPeriods()).hasSize(1);
    // Not reported as an ordinary cap: a human must resolve the declaration.
    assertThat(allocation.cappedRecordRefs()).isEmpty();
  }

  @Test
  @DisplayName("an empty record set allocates nothing and does not fail")
  void handlesNoRecords() {
    ConcurrencyAllocation allocation = allocator.allocate(List.of());

    assertThat(allocation.creditedPeriodHoursByRecordRef()).isEmpty();
    assertThat(allocation.capApplied()).isFalse();
    assertThat(allocation.contradictory()).isFalse();
  }

  @Test
  @DisplayName("allocation is deterministic across repeat runs")
  void isDeterministic() {
    List<AssessableRecord> records =
        List.of(
            record("REC-A", "2021-03-15", "2024-08-02", "37.5"),
            record("REC-B", "2022-06-01", "2023-06-30", "31"),
            record("REC-C", "2023-01-01", "2025-12-31", "22.5"));

    ConcurrencyAllocation first = allocator.allocate(records);
    ConcurrencyAllocation second = allocator.allocate(records);

    assertThat(first.creditedPeriodHoursByRecordRef())
        .isEqualTo(second.creditedPeriodHoursByRecordRef());
    assertThat(first.cappedPeriods()).isEqualTo(second.cappedPeriods());
  }
}
