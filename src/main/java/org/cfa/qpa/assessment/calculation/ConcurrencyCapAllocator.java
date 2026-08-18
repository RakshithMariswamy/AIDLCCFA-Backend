package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.springframework.stereotype.Component;

/**
 * Applies the 60-hours-per-week cap across an applicant's concurrent roles.
 *
 * <p>The cap is a limit on <em>credited weekly practice</em>, so it is applied to
 * declared hours before relevance and category weighting, per the requirement that
 * aggregate weekly practice is capped "before aggregation". Applying it after
 * weighting would let an applicant with three overlapping full-time roles carry
 * more than 60 hours of weighted practice into a week.
 *
 * <p><b>How overlap is handled.</b> The applicant's timeline is cut at every record
 * boundary into non-overlapping segments. Within a segment the set of active roles
 * is constant, so the cap can be applied once per segment and the result is exact
 * rather than approximated over the whole period.
 *
 * <p><b>How excess is allocated.</b> When active roles declare more than 60 hours in
 * a segment, each role is reduced <em>pro rata</em> by its declared hours. The
 * requirements do not state which role should lose hours (open question OQ-04), and
 * pro rata is the only allocation that does not silently prefer one category over
 * another — notably, it does not hand the surviving hours to whichever role happens
 * to be the most heavily weighted. See docs/DECISIONS.md (ASSUMPTION-05).
 *
 * <p><b>Impossible aggregates.</b> Declared concurrent hours above the hours in a
 * week are treated as contradictory input for a human to resolve, not as something
 * to cap. Capping them would convert an impossible declaration into a plausible
 * result.
 */
@Component
public class ConcurrencyCapAllocator {

  /**
   * Allocates credited period hours to each record under the weekly cap.
   *
   * <p>Records are keyed by {@code Record Ref}, which validation has already
   * guaranteed to be unique and non-blank within an applicant.
   */
  public ConcurrencyAllocation allocate(List<AssessableRecord> records) {
    Map<String, BigDecimal> credited = new LinkedHashMap<>();
    for (AssessableRecord record : records) {
      credited.put(record.recordRef(), BigDecimal.ZERO);
    }
    if (records.isEmpty()) {
      return new ConcurrencyAllocation(credited, Set.of(), List.of(), false, List.of());
    }

    Set<String> cappedRefs = new LinkedHashSet<>();
    List<ConcurrencyAllocation.CappedPeriod> cappedPeriods = new ArrayList<>();
    List<ConcurrencyAllocation.CappedPeriod> contradictoryPeriods = new ArrayList<>();

    for (Segment segment : segments(records)) {
      List<AssessableRecord> active =
          records.stream().filter(r -> r.covers(segment.from())).toList();
      if (active.isEmpty()) {
        continue;
      }

      BigDecimal declaredWeeklyHours =
          active.stream()
              .map(AssessableRecord::hoursPerWeek)
              .reduce(BigDecimal.ZERO, BigDecimal::add);

      // Weeks in this segment, pro rata: a segment need not be a whole week.
      BigDecimal segmentWeeks =
          BigDecimal.valueOf(segment.inclusiveDays())
              .divide(AssessmentPolicy.DAYS_PER_WEEK, AssessmentPolicy.MATH_CONTEXT);

      boolean overCap =
          declaredWeeklyHours.compareTo(AssessmentPolicy.CONCURRENT_WEEKLY_HOURS_CAP) > 0;
      boolean impossible =
          declaredWeeklyHours.compareTo(AssessmentPolicy.CONTRADICTORY_WEEKLY_HOURS) > 0;

      if (overCap) {
        List<String> refs = active.stream().map(AssessableRecord::recordRef).toList();
        ConcurrencyAllocation.CappedPeriod period =
            new ConcurrencyAllocation.CappedPeriod(
                segment.from(),
                segment.to(),
                AssessmentPolicy.scaleHours(declaredWeeklyHours),
                refs);
        if (impossible) {
          contradictoryPeriods.add(period);
        } else {
          cappedPeriods.add(period);
          cappedRefs.addAll(refs);
        }
      }

      // Pro-rata share of the cap when over it; the full declaration otherwise.
      BigDecimal scale =
          overCap
              ? AssessmentPolicy.CONCURRENT_WEEKLY_HOURS_CAP.divide(
                  declaredWeeklyHours, AssessmentPolicy.MATH_CONTEXT)
              : BigDecimal.ONE;

      for (AssessableRecord record : active) {
        BigDecimal creditedWeeklyHours =
            record.hoursPerWeek().multiply(scale, AssessmentPolicy.MATH_CONTEXT);
        BigDecimal segmentHours =
            creditedWeeklyHours.multiply(segmentWeeks, AssessmentPolicy.MATH_CONTEXT);
        credited.merge(record.recordRef(), segmentHours, BigDecimal::add);
      }
    }

    return new ConcurrencyAllocation(
        credited,
        cappedRefs,
        List.copyOf(cappedPeriods),
        !contradictoryPeriods.isEmpty(),
        List.copyOf(contradictoryPeriods));
  }

  /**
   * Cuts the applicant's timeline into segments within which the set of active
   * records does not change.
   *
   * <p>Boundaries are each record's start date and the day after its end date, so a
   * record that ends the day before another begins produces no spurious overlap.
   */
  private List<Segment> segments(List<AssessableRecord> records) {
    TreeSet<LocalDate> boundaries = new TreeSet<>(Comparator.naturalOrder());
    for (AssessableRecord record : records) {
      boundaries.add(record.startDate());
      boundaries.add(record.effectiveEndDate().plusDays(1));
    }

    List<LocalDate> ordered = new ArrayList<>(boundaries);
    List<Segment> segments = new ArrayList<>(Math.max(0, ordered.size() - 1));
    for (int i = 0; i < ordered.size() - 1; i++) {
      // Segments are half-open on the boundary list, inclusive in business terms.
      segments.add(new Segment(ordered.get(i), ordered.get(i + 1).minusDays(1)));
    }
    return segments;
  }

  /** A period, inclusive at both ends, over which the active record set is constant. */
  private record Segment(LocalDate from, LocalDate to) {
    long inclusiveDays() {
      return ChronoUnit.DAYS.between(from, to) + 1;
    }
  }
}
