package org.cfa.qpa.assessment.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.domain.IssueType;
import org.cfa.qpa.assessment.domain.PracticeCategory;
import org.cfa.qpa.assessment.reason.GeneratedReason;
import org.cfa.qpa.assessment.reason.ReasonGenerationService;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.cfa.qpa.assessment.validation.ValidationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Story b1bff4bb — incomplete and contradictory records kept separate from failure —
 * plus the shared-engine behaviour the whole system depends on.
 */
class AssessmentCalculationServiceTest {

  private static final LocalDate ASSESSMENT_DATE = LocalDate.of(2026, 8, 12);

  private final AssessmentCalculationService service =
      new AssessmentCalculationService(
          new ValidationService(),
          new ConcurrencyCapAllocator(),
          new RecordHoursCalculator(),
          new OutcomeEvaluator(new PracticeSpanCalculator()),
          new ReasonGenerationService());

  private static SubmittedRecord.Builder valid(String ref) {
    return SubmittedRecord.builder(ref)
        .roleTitle("Investment Analyst")
        .employer("Example Capital Ltd")
        .startDate(LocalDate.of(2020, 1, 1))
        .endDate(LocalDate.of(2023, 12, 31))
        .hoursPerWeek(new BigDecimal("40"))
        .relevantProportion(BigDecimal.ONE)
        .workingArrangement("Full-time")
        .practiceCategory(PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING.name())
        .description("Portfolio decisions.");
  }

  private static boolean hasReasonCode(ApplicantAssessment assessment, String code) {
    return assessment.reasons().stream().anyMatch(r -> r.reasonCode().equals(code));
  }

  @Test
  @DisplayName("AC-1: a record with a missing Start Date makes the applicant Incomplete")
  void marksMissingStartDateIncomplete() {
    SubmittedRecord bad = valid("REC-BAD").startDate(null).build();

    ApplicantAssessment assessment =
        service.assess("APP-1", List.of(valid("REC-OK").build(), bad), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.INCOMPLETE);
    assertThat(assessment.unassessableRecordCount()).isEqualTo(1);
    assertThat(assessment.issues())
        .anySatisfy(
            issue -> {
              assertThat(issue.recordRef()).isEqualTo("REC-BAD");
              assertThat(issue.type()).isEqualTo(IssueType.MISSING_START_DATE);
            });
    // The reason names the specific record and problem.
    assertThat(assessment.reasons())
        .anySatisfy(
            reason -> {
              assertThat(reason.message()).contains("REC-BAD");
              assertThat(reason.recordRef()).isEqualTo("REC-BAD");
            });
  }

  @Test
  @DisplayName("AC-1: an End Date before Start Date is Incomplete and names the condition")
  void marksReversedDatesIncomplete() {
    SubmittedRecord bad =
        valid("REC-REV")
            .startDate(LocalDate.of(2023, 6, 1))
            .endDate(LocalDate.of(2023, 1, 1))
            .build();

    ApplicantAssessment assessment = service.assess("APP-2", List.of(bad), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.INCOMPLETE);
    assertThat(assessment.issues())
        .singleElement()
        .satisfies(issue -> assertThat(issue.type()).isEqualTo(IssueType.END_DATE_BEFORE_START_DATE));
    assertThat(assessment.reasons())
        .anySatisfy(reason -> assertThat(reason.message()).contains("is before Start Date"));
  }

  @Test
  @DisplayName("AC-1: an unrecognised Practice Category is Incomplete")
  void marksUnrecognisedCategoryIncomplete() {
    SubmittedRecord bad = valid("REC-CAT").practiceCategory("Investment wizardry").build();

    ApplicantAssessment assessment = service.assess("APP-3", List.of(bad), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.INCOMPLETE);
    assertThat(assessment.reasons())
        .anySatisfy(reason -> assertThat(reason.message()).contains("Investment wizardry"));
  }

  @Test
  @DisplayName("AC-1: impossible Hours Per Week is Incomplete")
  void marksImplausibleHoursIncomplete() {
    SubmittedRecord bad = valid("REC-HRS").hoursPerWeek(new BigDecimal("400")).build();

    ApplicantAssessment assessment = service.assess("APP-4", List.of(bad), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.INCOMPLETE);
    assertThat(assessment.issues())
        .singleElement()
        .satisfies(
            issue -> assertThat(issue.type()).isEqualTo(IssueType.IMPLAUSIBLE_HOURS_PER_WEEK));
  }

  @Test
  @DisplayName("AC-2: an ongoing role is assessed up to the assessment date")
  void assessesOngoingRoleToTheAssessmentDate() {
    SubmittedRecord ongoing =
        valid("REC-ON").startDate(LocalDate.of(2026, 7, 1)).endDate(null).build();

    ApplicantAssessment assessment = service.assess("APP-5", List.of(ongoing), ASSESSMENT_DATE);

    // 1 July to 12 August inclusive is 43 days at 40 hours per week.
    RecordContribution contribution = assessment.contributions().get(0);
    assertThat(contribution.periodDays()).isEqualTo(43);
    assertThat(assessment.assessmentDate()).isEqualTo(ASSESSMENT_DATE);
    assertThat(assessment.issues()).isEmpty();
  }

  @Test
  @DisplayName("AC-3: Incomplete never yields a qualifying or deficiency outcome")
  void keepsIncompleteDistinctFromFailure() {
    // These records alone would comfortably qualify.
    SubmittedRecord strong =
        valid("REC-STRONG")
            .startDate(LocalDate.of(2015, 1, 1))
            .endDate(LocalDate.of(2023, 12, 31))
            .build();
    SubmittedRecord broken = valid("REC-BROKEN").hoursPerWeek(null).build();

    ApplicantAssessment assessment =
        service.assess("APP-6", List.of(strong, broken), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.INCOMPLETE);
    assertThat(assessment.outcome())
        .isNotIn(
            AssessmentOutcome.QUALIFIED,
            AssessmentOutcome.SHORT_OF_HOURS,
            AssessmentOutcome.SHORT_OF_DURATION,
            AssessmentOutcome.INSUFFICIENT_RELEVANCE);
    // The measures for the assessable record are still reported.
    assertThat(assessment.qualifyingHours()).isGreaterThan(new BigDecimal("3600"));
  }

  @Test
  @DisplayName("AC-4: contradictory concurrent hours are routed to Manual review")
  void routesContradictionsToManualReview() {
    SubmittedRecord first = valid("REC-1").hoursPerWeek(new BigDecimal("100")).build();
    SubmittedRecord second = valid("REC-2").hoursPerWeek(new BigDecimal("100")).build();

    ApplicantAssessment assessment =
        service.assess("APP-7", List.of(first, second), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.MANUAL_REVIEW);
    assertThat(assessment.issues())
        .anySatisfy(
            issue ->
                assertThat(issue.type()).isEqualTo(IssueType.CONTRADICTORY_CONCURRENT_HOURS));
    assertThat(hasReasonCode(assessment, "MANUAL_REVIEW")).isTrue();
  }

  @Test
  @DisplayName("Manual review outranks Incomplete when both are present")
  void prefersManualReviewOverIncomplete() {
    SubmittedRecord contradictoryA = valid("REC-1").hoursPerWeek(new BigDecimal("100")).build();
    SubmittedRecord contradictoryB = valid("REC-2").hoursPerWeek(new BigDecimal("100")).build();
    SubmittedRecord incomplete = valid("REC-3").startDate(null).build();

    ApplicantAssessment assessment =
        service.assess(
            "APP-8", List.of(contradictoryA, contradictoryB, incomplete), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.MANUAL_REVIEW);
  }

  @Test
  @DisplayName("an applicant with no assessable records at all is Incomplete, not short of hours")
  void treatsNoAssessableRecordsAsIncomplete() {
    ApplicantAssessment assessment =
        service.assess("APP-9", List.of(valid("REC-X").startDate(null).build()), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.INCOMPLETE);
    assertThat(assessment.qualifyingHours()).isNull();
    assertThat(assessment.contributions()).isEmpty();
  }

  @Test
  @DisplayName("a duplicate Record Ref within one applicant is Incomplete")
  void rejectsDuplicateRecordRefs() {
    ApplicantAssessment assessment =
        service.assess(
            "APP-10", List.of(valid("REC-DUP").build(), valid("REC-DUP").build()), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.INCOMPLETE);
    assertThat(assessment.issues())
        .anySatisfy(
            issue -> assertThat(issue.type()).isEqualTo(IssueType.DUPLICATE_RECORD_REF));
  }

  @Test
  @DisplayName("an unrelated-activity record is retained in the contributions at zero")
  void retainsUnrelatedActivityRecords() {
    SubmittedRecord unrelated =
        valid("REC-UNREL").practiceCategory(PracticeCategory.UNRELATED_ACTIVITY.name()).build();

    ApplicantAssessment assessment =
        service.assess("APP-11", List.of(valid("REC-OK").build(), unrelated), ASSESSMENT_DATE);

    assertThat(assessment.contributions()).hasSize(2);
    assertThat(assessment.contributions())
        .anySatisfy(
            contribution -> {
              assertThat(contribution.recordRef()).isEqualTo("REC-UNREL");
              assertThat(contribution.qualifyingHours()).isEqualByComparingTo("0.00");
            });
  }

  @Test
  @DisplayName("capping is explained and attributed in the persisted reasons")
  void explainsConcurrencyCappingInReasons() {
    SubmittedRecord first = valid("REC-1").hoursPerWeek(new BigDecimal("40")).build();
    SubmittedRecord second = valid("REC-2").hoursPerWeek(new BigDecimal("40")).build();

    ApplicantAssessment assessment =
        service.assess("APP-12", List.of(first, second), ASSESSMENT_DATE);

    assertThat(hasReasonCode(assessment, "CONCURRENT_HOURS_CAP_APPLIED")).isTrue();
    assertThat(assessment.reasons())
        .anySatisfy(
            reason -> {
              assertThat(reason.reasonCode()).isEqualTo("CONCURRENT_HOURS_CAP_APPLIED");
              assertThat(reason.message()).contains("REC-1").contains("REC-2").contains("60");
            });
    assertThat(assessment.contributions())
        .allSatisfy(contribution -> assertThat(contribution.concurrencyCapped()).isTrue());
  }

  @Test
  @DisplayName("reasons are sequenced from 1 without gaps")
  void sequencesReasonsContiguously() {
    ApplicantAssessment assessment =
        service.assess(
            "APP-13",
            List.of(valid("REC-1").build(), valid("REC-BAD").startDate(null).build()),
            ASSESSMENT_DATE);

    List<Integer> sequence =
        assessment.reasons().stream().map(GeneratedReason::sequenceNumber).toList();
    assertThat(sequence).isEqualTo(java.util.stream.IntStream.rangeClosed(1, sequence.size())
        .boxed()
        .toList());
  }

  @Test
  @DisplayName("the same submission assessed twice produces identical results and reasons")
  void isDeterministic() {
    List<SubmittedRecord> records =
        List.of(
            valid("REC-1").hoursPerWeek(new BigDecimal("37.5")).build(),
            valid("REC-2")
                .startDate(LocalDate.of(2021, 3, 15))
                .endDate(null)
                .hoursPerWeek(new BigDecimal("22.5"))
                .practiceCategory("Investment support & analysis")
                .build());

    ApplicantAssessment first = service.assess("APP-14", records, ASSESSMENT_DATE);
    ApplicantAssessment second = service.assess("APP-14", records, ASSESSMENT_DATE);

    assertThat(first.outcome()).isEqualTo(second.outcome());
    assertThat(first.qualifyingHours()).isEqualByComparingTo(second.qualifyingHours());
    assertThat(first.reasons()).isEqualTo(second.reasons());
    assertThat(first.contributions()).isEqualTo(second.contributions());
  }

  /**
   * Every reason message must be fully rendered.
   *
   * <p>Regression guard: {@code String.formatted} binds only to the literal it follows, so
   * a format string split across a concatenation silently ships "%s" to the user. That
   * reached a running deployment once; asserting it over every outcome catches any
   * recurrence in a message this suite does not read individually.
   */
  @Test
  @DisplayName("no reason message contains an unresolved format placeholder")
  void rendersEveryReasonMessageFully() {
    List<List<SubmittedRecord>> submissions =
        List.of(
            // QUALIFIED
            List.of(valid("REC-1").startDate(LocalDate.of(2015, 1, 1)).build()),
            // SHORT_OF_HOURS
            List.of(
                valid("REC-1")
                    .startDate(LocalDate.of(2020, 1, 1))
                    .endDate(LocalDate.of(2023, 1, 1))
                    .hoursPerWeek(new BigDecimal("5"))
                    .build()),
            // SHORT_OF_DURATION
            List.of(
                valid("REC-1")
                    .startDate(LocalDate.of(2023, 1, 1))
                    .endDate(LocalDate.of(2024, 1, 1))
                    .build()),
            // INSUFFICIENT_RELEVANCE
            List.of(
                valid("REC-1")
                    .practiceCategory(PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS.name())
                    .startDate(LocalDate.of(2015, 1, 1))
                    .build()),
            // INCOMPLETE
            List.of(valid("REC-1").startDate(null).build()),
            // MANUAL_REVIEW
            List.of(
                valid("REC-1").hoursPerWeek(new BigDecimal("100")).build(),
                valid("REC-2").hoursPerWeek(new BigDecimal("100")).build()),
            // Concurrency capping applied
            List.of(
                valid("REC-1").hoursPerWeek(new BigDecimal("40")).build(),
                valid("REC-2").hoursPerWeek(new BigDecimal("40")).build()));

    for (List<SubmittedRecord> records : submissions) {
      ApplicantAssessment assessment = service.assess("APP-FORMAT", records, ASSESSMENT_DATE);

      assertThat(assessment.reasons())
          .describedAs("reasons for outcome %s", assessment.outcome())
          .isNotEmpty()
          .allSatisfy(
              reason ->
                  assertThat(reason.message())
                      .describedAs("reason %s", reason.reasonCode())
                      .doesNotContain("%s")
                      .doesNotContain("%d")
                      .doesNotContain("%n")
                      .doesNotContain("null"));
    }
  }

  @Test
  @DisplayName("a fully valid strong applicant qualifies with measures reported")
  void qualifiesAStrongApplicant() {
    SubmittedRecord record =
        valid("REC-1")
            .startDate(LocalDate.of(2020, 1, 1))
            .endDate(LocalDate.of(2023, 12, 31))
            .build();

    ApplicantAssessment assessment = service.assess("APP-15", List.of(record), ASSESSMENT_DATE);

    assertThat(assessment.outcome()).isEqualTo(AssessmentOutcome.QUALIFIED);
    assertThat(assessment.practiceSpanMonths()).isEqualTo(48);
    assertThat(assessment.calculationVersion()).isEqualTo("QPA-2026-01-v1");
    assertThat(hasReasonCode(assessment, "QUALIFYING_MEASURES")).isTrue();
  }
}
