package org.cfa.qpa.assessment.calculation;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Calculates an applicant's practice span in whole months.
 *
 * <p><b>Method.</b> Overlapping and adjacent employment periods are merged, and the
 * whole months in each merged period are summed. Gaps between roles do not count:
 * the requirement is a duration of practice, so a period in which the applicant was
 * not practising cannot contribute to it. Concurrent roles count once, not twice.
 *
 * <p><b>Whole months.</b> A period is measured from its first day to the day after
 * its last day, so 1 January to 30 June inclusive is six months rather than five
 * months and 29 days. Part-months are truncated, which is the conservative reading
 * of a minimum-duration threshold.
 *
 * <p><b>Unrelated activity does not extend the span.</b> A zero-weight category is not
 * practice by definition, so counting it towards a <em>practice</em>-duration
 * requirement would let an applicant reach 30 months on work the rules explicitly
 * exclude. Such records are still retained and reported — they simply contribute
 * neither hours nor duration.
 *
 * <p>The requirements do not specify a month-span method (open question OQ-03), so this
 * behaviour is recorded in docs/DECISIONS.md (ASSUMPTION-02 and ASSUMPTION-03) and must
 * be confirmed by Membership Operations before production certification.
 */
@Component
public class PracticeSpanCalculator {

  /** Whole months of practice across the records, ignoring gaps and double-counting. */
  public int spanMonths(List<AssessableRecord> records) {
    int months = 0;
    for (Period period : mergedPeriods(records)) {
      months += (int) ChronoUnit.MONTHS.between(period.from(), period.to().plusDays(1));
    }
    return months;
  }

  /**
   * Merges the practice periods into non-overlapping ranges, earliest first.
   *
   * <p>Periods that touch or abut are merged: a role ending on 31 January followed by
   * one starting on 1 February is continuous practice, not two separate spans.
   */
  public List<Period> mergedPeriods(List<AssessableRecord> records) {
    List<Period> sorted =
        records.stream()
            .filter(r -> r.category().weight().signum() > 0)
            .map(r -> new Period(r.startDate(), r.effectiveEndDate()))
            .sorted(Comparator.comparing(Period::from).thenComparing(Period::to))
            .toList();

    List<Period> merged = new ArrayList<>();
    for (Period period : sorted) {
      if (merged.isEmpty()) {
        merged.add(period);
        continue;
      }
      Period last = merged.get(merged.size() - 1);
      // Abutting counts as continuous, hence plusDays(1) rather than a strict overlap.
      if (!period.from().isAfter(last.to().plusDays(1))) {
        LocalDate end = period.to().isAfter(last.to()) ? period.to() : last.to();
        merged.set(merged.size() - 1, new Period(last.from(), end));
      } else {
        merged.add(period);
      }
    }
    return merged;
  }

  /** A date range, inclusive at both ends. */
  public record Period(LocalDate from, LocalDate to) {}
}
