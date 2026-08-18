package org.cfa.qpa.assessment.reason;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.cfa.qpa.assessment.calculation.ConcurrencyAllocation;
import org.cfa.qpa.assessment.calculation.OutcomeEvaluation;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.cfa.qpa.assessment.validation.RecordIssue;
import org.springframework.stereotype.Service;

/**
 * Produces the explanation an assessor reads back to an applicant.
 *
 * <p>Reasons are generated once, persisted with the assessment, and never
 * regenerated on read — a stored decision must keep the wording it was given, even if
 * the rules change later. Ordering is deterministic: issue reasons first, so an
 * unassessable record is the first thing an assessor sees, then the outcome, then the
 * numeric detail.
 *
 * <p>Every failed rule is stated with its numeric shortfall, because "short of hours"
 * without "by 480 hours" cannot be actioned by the applicant.
 */
@Service
public class ReasonGenerationService {

  /**
   * Builds the ordered reasons for an assessment.
   *
   * @param outcome the final outcome, after issue precedence
   * @param evaluation the measured outcome, or null when nothing was assessable
   * @param issues problems found during validation
   * @param allocation the concurrent-role cap result, or null when there were no
   *     assessable records
   */
  public List<GeneratedReason> generate(
      AssessmentOutcome outcome,
      OutcomeEvaluation evaluation,
      List<RecordIssue> issues,
      ConcurrencyAllocation allocation) {

    List<GeneratedReason> reasons = new ArrayList<>();
    Sequence sequence = new Sequence();

    for (RecordIssue issue : issues) {
      reasons.add(
          new GeneratedReason(
              sequence.next(),
              issue.type().name(),
              "%s could not be assessed: %s".formatted(issue.identifier(), issue.detail()),
              issue.recordRef()));
    }

    if (allocation != null && allocation.capApplied()) {
      reasons.add(
          new GeneratedReason(
              sequence.next(),
              "CONCURRENT_HOURS_CAP_APPLIED",
              concurrencyMessage(allocation),
              null));
      // Attribute the cap to each affected record so a per-record view explains itself.
      for (String recordRef : allocation.cappedRecordRefs()) {
        reasons.add(
            new GeneratedReason(
                sequence.next(),
                "CONCURRENT_HOURS_CAP_RECORD",
                "Record Ref %s had hours reduced by the %s hour per week concurrent-role cap."
                    .formatted(recordRef, plain(AssessmentPolicy.CONCURRENT_WEEKLY_HOURS_CAP)),
                recordRef));
      }
    }

    reasons.add(
        new GeneratedReason(sequence.next(), outcome.name(), outcomeMessage(outcome), null));

    if (evaluation != null) {
      reasons.addAll(measureReasons(outcome, evaluation, sequence));
    }

    return List.copyOf(reasons);
  }

  private String outcomeMessage(AssessmentOutcome outcome) {
    return switch (outcome) {
      case QUALIFIED ->
          "The applicant meets the qualifying-hours, duration, and direct investment "
              + "decision-making requirements.";
      case SHORT_OF_HOURS -> "The applicant has not accumulated enough qualifying hours.";
      case SHORT_OF_DURATION ->
          "The applicant's practice does not span enough months, regardless of the hours "
              + "accumulated.";
      case INSUFFICIENT_RELEVANCE ->
          "Too little of the applicant's qualifying practice is direct investment "
              + "decision-making work.";
      case INCOMPLETE ->
          "The applicant cannot be assessed because at least one employment record is "
              + "incomplete. This is not a decision that the applicant does not meet the "
              + "requirement.";
      case MANUAL_REVIEW ->
          "The applicant's declared information is contradictory or ambiguous and needs a "
              + "human decision before an outcome can be given.";
    };
  }

  private List<GeneratedReason> measureReasons(
      AssessmentOutcome outcome, OutcomeEvaluation evaluation, Sequence sequence) {
    List<GeneratedReason> reasons = new ArrayList<>();

    if (evaluation.hoursShortfall().signum() > 0) {
      reasons.add(
          new GeneratedReason(
              sequence.next(),
              "QUALIFYING_HOURS_SHORTFALL",
              "Qualifying hours are %s against the %s required, a shortfall of %s hours."
                  .formatted(
                      plain(evaluation.qualifyingHours()),
                      plain(AssessmentPolicy.REQUIRED_QUALIFYING_HOURS),
                      plain(evaluation.hoursShortfall())),
              null));
    }

    if (evaluation.monthsShortfall() > 0) {
      reasons.add(
          new GeneratedReason(
              sequence.next(),
              "PRACTICE_SPAN_SHORTFALL",
              "Practice spans %d months against the %d required, a shortfall of %d months."
                  .formatted(
                      evaluation.practiceSpanMonths(),
                      AssessmentPolicy.REQUIRED_PRACTICE_SPAN_MONTHS,
                      evaluation.monthsShortfall()),
              null));
    }

    if (outcome == AssessmentOutcome.INSUFFICIENT_RELEVANCE) {
      // The format string is a single literal: `.formatted` binds only to the literal it
      // follows, so splitting it across a concatenation would leave placeholders unfilled.
      reasons.add(
          new GeneratedReason(
              sequence.next(),
              "DIRECT_PROPORTION_SHORTFALL",
              "Direct investment decision-making work is %s of qualifying hours against the %s required, a shortfall of %s."
                  .formatted(
                      percent(evaluation.directQualifyingHoursProportion()),
                      percent(AssessmentPolicy.REQUIRED_DIRECT_PROPORTION),
                      percent(evaluation.directProportionShortfall())),
              null));
    }

    if (outcome == AssessmentOutcome.QUALIFIED) {
      reasons.add(
          new GeneratedReason(
              sequence.next(),
              "QUALIFYING_MEASURES",
              "Qualifying hours %s, practice span %d months, direct investment decision-making work %s of qualifying hours."
                  .formatted(
                      plain(evaluation.qualifyingHours()),
                      evaluation.practiceSpanMonths(),
                      percent(evaluation.directQualifyingHoursProportion())),
              null));
    }
    return reasons;
  }

  private String concurrencyMessage(ConcurrencyAllocation allocation) {
    StringBuilder message = new StringBuilder();
    message
        .append("Concurrent-hours capping was applied: declared hours across overlapping ")
        .append("roles exceeded ")
        .append(plain(AssessmentPolicy.CONCURRENT_WEEKLY_HOURS_CAP))
        .append(" hours per week. Affected records: ")
        .append(String.join(", ", allocation.cappedRecordRefs()))
        .append('.');

    for (ConcurrencyAllocation.CappedPeriod period : allocation.cappedPeriods()) {
      message
          .append(" Between ")
          .append(period.from())
          .append(" and ")
          .append(period.to())
          .append(", ")
          .append(plain(period.declaredWeeklyHours()))
          .append(" hours per week were declared across ")
          .append(String.join(", ", period.recordRefs()))
          .append('.');
    }
    return message.toString();
  }

  /** Trims trailing zeros so a reason reads "3600" rather than "3600.00". */
  private String plain(BigDecimal value) {
    if (value == null) {
      return "not calculated";
    }
    return value.stripTrailingZeros().toPlainString();
  }

  private String percent(BigDecimal proportion) {
    if (proportion == null) {
      return "not calculated";
    }
    return proportion
            .multiply(new BigDecimal("100"))
            .setScale(1, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
        + "%";
  }

  /** Hands out 1-based sequence numbers in generation order. */
  private static final class Sequence {
    private int value;

    int next() {
      return ++value;
    }
  }
}
