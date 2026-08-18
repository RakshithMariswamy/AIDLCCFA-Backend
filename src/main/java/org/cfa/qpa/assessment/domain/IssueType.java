package org.cfa.qpa.assessment.domain;

/**
 * Why a submitted employment record could not be assessed as declared.
 *
 * <p>Each issue carries the outcome it forces. The distinction matters: a record with
 * a missing start date is <em>incomplete</em> and needs more information, whereas a
 * date that could be read two different ways is a <em>contradiction</em> that a human
 * must resolve — guessing between 3 April and 4 March would silently change a result.
 */
public enum IssueType {
  MISSING_RECORD_REF("Record Ref is missing.", AssessmentOutcome.INCOMPLETE),
  DUPLICATE_RECORD_REF("Record Ref is declared more than once.", AssessmentOutcome.INCOMPLETE),
  MISSING_START_DATE("Start Date is missing.", AssessmentOutcome.INCOMPLETE),
  UNPARSEABLE_START_DATE("Start Date could not be read as a date.", AssessmentOutcome.INCOMPLETE),
  UNPARSEABLE_END_DATE("End Date could not be read as a date.", AssessmentOutcome.INCOMPLETE),
  END_DATE_BEFORE_START_DATE(
      "End Date is before Start Date.", AssessmentOutcome.INCOMPLETE),
  MISSING_HOURS_PER_WEEK("Hours Per Week is missing.", AssessmentOutcome.INCOMPLETE),
  UNPARSEABLE_HOURS_PER_WEEK(
      "Hours Per Week could not be read as a number.", AssessmentOutcome.INCOMPLETE),
  IMPLAUSIBLE_HOURS_PER_WEEK(
      "Hours Per Week is outside the plausible range for one role.",
      AssessmentOutcome.INCOMPLETE),
  MISSING_RELEVANT_PROPORTION(
      "Relevant Proportion is missing.", AssessmentOutcome.INCOMPLETE),
  RELEVANT_PROPORTION_OUT_OF_RANGE(
      "Relevant Proportion is outside 0 to 1.", AssessmentOutcome.INCOMPLETE),
  UNRECOGNISED_PRACTICE_CATEGORY(
      "Practice Category is not one of the four approved categories.",
      AssessmentOutcome.INCOMPLETE),
  MISSING_START_DATE_FOR_ONGOING_ROLE(
      "An ongoing role cannot be assessed without a Start Date.",
      AssessmentOutcome.INCOMPLETE),

  AMBIGUOUS_START_DATE(
      "Start Date could be read as either day-first or month-first.",
      AssessmentOutcome.MANUAL_REVIEW),
  AMBIGUOUS_END_DATE(
      "End Date could be read as either day-first or month-first.",
      AssessmentOutcome.MANUAL_REVIEW),
  CONTRADICTORY_CONCURRENT_HOURS(
      "Concurrent roles declare more hours than a week contains.",
      AssessmentOutcome.MANUAL_REVIEW);

  private final String defaultMessage;
  private final AssessmentOutcome forcedOutcome;

  IssueType(String defaultMessage, AssessmentOutcome forcedOutcome) {
    this.defaultMessage = defaultMessage;
    this.forcedOutcome = forcedOutcome;
  }

  public String defaultMessage() {
    return defaultMessage;
  }

  /** The outcome this issue forces, overriding any calculated deficiency outcome. */
  public AssessmentOutcome forcedOutcome() {
    return forcedOutcome;
  }

  /** True when the record itself cannot be calculated and must be excluded from totals. */
  public boolean makesRecordUnassessable() {
    return this != CONTRADICTORY_CONCURRENT_HOURS;
  }
}
