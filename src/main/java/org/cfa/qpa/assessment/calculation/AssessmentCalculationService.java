package org.cfa.qpa.assessment.calculation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.cfa.qpa.assessment.domain.IssueType;
import org.cfa.qpa.assessment.reason.GeneratedReason;
import org.cfa.qpa.assessment.reason.ReasonGenerationService;
import org.cfa.qpa.assessment.validation.RecordIssue;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.cfa.qpa.assessment.validation.ValidationService;
import org.springframework.stereotype.Service;

/**
 * The one assessment engine. Both the typed single case and every applicant in a bulk
 * run go through this method, which is what makes identical data produce identical
 * outcomes and reasons in either workflow.
 *
 * <p>The sequence is: validate, cap concurrent hours, weight each record, measure the
 * applicant, then let any validation issue override the measured outcome. Issues are
 * applied last on purpose — the measures are still calculated and persisted for the
 * assessable records, so an assessor can see how far an incomplete applicant had got.
 */
@Service
public class AssessmentCalculationService {

  private final ValidationService validationService;
  private final ConcurrencyCapAllocator concurrencyCapAllocator;
  private final RecordHoursCalculator recordHoursCalculator;
  private final OutcomeEvaluator outcomeEvaluator;
  private final ReasonGenerationService reasonGenerationService;

  public AssessmentCalculationService(
      ValidationService validationService,
      ConcurrencyCapAllocator concurrencyCapAllocator,
      RecordHoursCalculator recordHoursCalculator,
      OutcomeEvaluator outcomeEvaluator,
      ReasonGenerationService reasonGenerationService) {
    this.validationService = validationService;
    this.concurrencyCapAllocator = concurrencyCapAllocator;
    this.recordHoursCalculator = recordHoursCalculator;
    this.outcomeEvaluator = outcomeEvaluator;
    this.reasonGenerationService = reasonGenerationService;
  }

  /**
   * Assesses one applicant's declared employment history.
   *
   * @param applicantRef the reference the records were grouped by
   * @param records every record submitted for the applicant, in submission order
   * @param assessmentDate the date ongoing roles are assessed up to; supplied
   *     explicitly so a repeat run of the same data returns the same answer
   */
  public ApplicantAssessment assess(
      String applicantRef, List<SubmittedRecord> records, LocalDate assessmentDate) {

    ValidationService.Result validation = validationService.validate(records, assessmentDate);
    List<RecordIssue> issues = new ArrayList<>(validation.issues());

    ConcurrencyAllocation allocation = concurrencyCapAllocator.allocate(validation.assessable());

    // Impossible aggregate hours are a contradiction in the declaration, so they are
    // recorded as an applicant-level issue rather than against a single record.
    if (allocation.contradictory()) {
      for (ConcurrencyAllocation.CappedPeriod period : allocation.contradictoryPeriods()) {
        issues.add(
            RecordIssue.of(
                null,
                null,
                IssueType.CONTRADICTORY_CONCURRENT_HOURS,
                "Between %s and %s, %s hours per week were declared across %s, which exceeds the "
                    .formatted(
                        period.from(),
                        period.to(),
                        period.declaredWeeklyHours().stripTrailingZeros().toPlainString(),
                        String.join(", ", period.recordRefs()))
                    + "hours available in a week."));
      }
    }

    List<RecordContribution> contributions = new ArrayList<>();
    for (AssessableRecord record : validation.assessable()) {
      contributions.add(
          recordHoursCalculator.contribute(
              record, allocation.creditedPeriodHoursByRecordRef().get(record.recordRef())));
    }

    OutcomeEvaluation evaluation =
        validation.assessable().isEmpty()
            ? null
            : outcomeEvaluator.evaluate(validation.assessable(), contributions);

    AssessmentOutcome outcome = decideOutcome(evaluation, issues);
    List<GeneratedReason> reasons =
        reasonGenerationService.generate(outcome, evaluation, issues, allocation);

    return new ApplicantAssessment(
        applicantRef,
        outcome,
        assessmentDate,
        AssessmentPolicy.CALCULATION_VERSION,
        evaluation == null ? null : evaluation.qualifyingHours(),
        evaluation == null ? null : evaluation.practiceSpanMonths(),
        evaluation == null ? null : evaluation.directQualifyingHours(),
        evaluation == null ? null : evaluation.directQualifyingHoursProportion(),
        evaluation == null ? null : evaluation.hoursShortfall(),
        evaluation == null ? null : evaluation.monthsShortfall(),
        List.copyOf(contributions),
        List.copyOf(issues),
        reasons,
        records.size(),
        validation.unassessableRecordRefs().size());
  }

  /**
   * Applies outcome precedence.
   *
   * <p>Any issue forces its own outcome over a measured one, and the strongest issue
   * wins: a contradiction needing human judgement outranks incompleteness, and both
   * outrank every deficiency outcome. An applicant with no assessable records at all is
   * incomplete rather than short of hours — reporting a zero total as a failure would be
   * exactly the false negative this system must not produce.
   */
  private AssessmentOutcome decideOutcome(
      OutcomeEvaluation evaluation, List<RecordIssue> issues) {

    AssessmentOutcome forced =
        issues.stream()
            .map(issue -> issue.type().forcedOutcome())
            .min(java.util.Comparator.comparingInt(AssessmentOutcome::precedence))
            .orElse(null);

    if (forced != null) {
      return forced;
    }
    if (evaluation == null) {
      return AssessmentOutcome.INCOMPLETE;
    }
    return evaluation.outcome();
  }
}
