package org.cfa.qpa.assessment.validation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.cfa.qpa.assessment.calculation.AssessableRecord;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.cfa.qpa.assessment.domain.IssueType;
import org.cfa.qpa.assessment.domain.PracticeCategory;
import org.springframework.stereotype.Service;

/**
 * Decides which submitted records can be calculated, and why the rest cannot.
 *
 * <p>Nothing is ever discarded. A record that fails validation is reported as an issue
 * against its own reference and is still persisted by the caller, because the governing
 * constraint on this system is that an applicant whose data could not be assessed must
 * never be reported as having failed the requirement.
 */
@Service
public class ValidationService {

  /**
   * The outcome of validating one applicant's submitted records.
   *
   * @param assessable records that can be calculated
   * @param issues every problem found, in submission order
   * @param unassessableRecordRefs references of records excluded from calculation
   */
  public record Result(
      List<AssessableRecord> assessable,
      List<RecordIssue> issues,
      Set<String> unassessableRecordRefs) {

    public boolean hasIssues() {
      return !issues.isEmpty();
    }
  }

  /**
   * Validates an applicant's records against the assessment date.
   *
   * @param records the submitted records, in submission order
   * @param assessmentDate the date an ongoing role is assessed up to; also the upper
   *     bound for a plausible start date
   */
  public Result validate(List<SubmittedRecord> records, LocalDate assessmentDate) {
    List<AssessableRecord> assessable = new ArrayList<>();
    List<RecordIssue> issues = new ArrayList<>();
    Set<String> unassessable = new HashSet<>();

    Set<String> seenRefs = new HashSet<>();
    // Preserves submission order for deterministic reason sequencing.
    Map<String, SubmittedRecord> byRef = new LinkedHashMap<>();

    for (SubmittedRecord record : records) {
      List<RecordIssue> recordIssues = new ArrayList<>(record.parseIssues());
      String ref = record.recordRef();

      if (ref == null || ref.isBlank()) {
        recordIssues.add(
            RecordIssue.of(null, record.sourceRowNumber(), IssueType.MISSING_RECORD_REF));
      } else if (!seenRefs.add(ref)) {
        recordIssues.add(
            RecordIssue.of(ref, record.sourceRowNumber(), IssueType.DUPLICATE_RECORD_REF));
      } else {
        byRef.put(ref, record);
      }

      recordIssues.addAll(validateDates(record));
      recordIssues.addAll(validateHours(record));
      recordIssues.addAll(validateRelevantProportion(record));
      Optional<PracticeCategory> category = validateCategory(record, recordIssues);

      boolean blocked =
          recordIssues.stream().anyMatch(issue -> issue.type().makesRecordUnassessable());

      issues.addAll(recordIssues);

      if (blocked) {
        if (ref != null && !ref.isBlank()) {
          unassessable.add(ref);
        }
        continue;
      }

      LocalDate effectiveEnd = record.endDate() == null ? assessmentDate : record.endDate();
      assessable.add(
          new AssessableRecord(
              ref,
              record.startDate(),
              effectiveEnd,
              record.hoursPerWeek(),
              record.relevantProportion(),
              category.orElseThrow()));
    }

    return new Result(List.copyOf(assessable), List.copyOf(issues), Set.copyOf(unassessable));
  }

  private List<RecordIssue> validateDates(SubmittedRecord record) {
    List<RecordIssue> issues = new ArrayList<>();
    String ref = record.recordRef();
    Integer row = record.sourceRowNumber();

    // An unreadable date is already reported by the parser; do not report it twice.
    boolean startUnreadable = record.hasIssue(IssueType.UNPARSEABLE_START_DATE);
    boolean startAmbiguous = record.hasIssue(IssueType.AMBIGUOUS_START_DATE);

    if (record.startDate() == null && !startUnreadable && !startAmbiguous) {
      issues.add(
          RecordIssue.of(
              ref,
              row,
              record.endDate() == null
                  ? IssueType.MISSING_START_DATE_FOR_ONGOING_ROLE
                  : IssueType.MISSING_START_DATE));
    }

    if (record.startDate() != null
        && record.endDate() != null
        && record.endDate().isBefore(record.startDate())) {
      issues.add(
          RecordIssue.of(
              ref,
              row,
              IssueType.END_DATE_BEFORE_START_DATE,
              "End Date %s is before Start Date %s."
                  .formatted(record.endDate(), record.startDate())));
    }
    return issues;
  }

  private List<RecordIssue> validateHours(SubmittedRecord record) {
    String ref = record.recordRef();
    Integer row = record.sourceRowNumber();

    if (record.hasIssue(IssueType.UNPARSEABLE_HOURS_PER_WEEK)) {
      return List.of();
    }
    if (record.hoursPerWeek() == null) {
      return List.of(RecordIssue.of(ref, row, IssueType.MISSING_HOURS_PER_WEEK));
    }
    BigDecimal hours = record.hoursPerWeek();
    if (hours.signum() < 0
        || hours.compareTo(AssessmentPolicy.MAX_PLAUSIBLE_HOURS_PER_WEEK) > 0) {
      return List.of(
          RecordIssue.of(
              ref,
              row,
              IssueType.IMPLAUSIBLE_HOURS_PER_WEEK,
              "Hours Per Week of %s is outside the plausible range 0 to %s for one role."
                  .formatted(
                      hours.toPlainString(),
                      AssessmentPolicy.MAX_PLAUSIBLE_HOURS_PER_WEEK.stripTrailingZeros()
                          .toPlainString())));
    }
    return List.of();
  }

  private List<RecordIssue> validateRelevantProportion(SubmittedRecord record) {
    String ref = record.recordRef();
    Integer row = record.sourceRowNumber();

    if (record.relevantProportion() == null) {
      return List.of(RecordIssue.of(ref, row, IssueType.MISSING_RELEVANT_PROPORTION));
    }
    BigDecimal proportion = record.relevantProportion();
    if (proportion.signum() < 0 || proportion.compareTo(BigDecimal.ONE) > 0) {
      return List.of(
          RecordIssue.of(
              ref,
              row,
              IssueType.RELEVANT_PROPORTION_OUT_OF_RANGE,
              "Relevant Proportion of %s is outside 0 to 1."
                  .formatted(proportion.toPlainString())));
    }
    return List.of();
  }

  private Optional<PracticeCategory> validateCategory(
      SubmittedRecord record, List<RecordIssue> recordIssues) {
    Optional<PracticeCategory> category = PracticeCategory.resolve(record.practiceCategory());
    if (category.isEmpty()) {
      String submitted =
          record.practiceCategory() == null || record.practiceCategory().isBlank()
              ? "no value"
              : "\"" + record.practiceCategory().trim() + "\"";
      recordIssues.add(
          RecordIssue.of(
              record.recordRef(),
              record.sourceRowNumber(),
              IssueType.UNRECOGNISED_PRACTICE_CATEGORY,
              "Practice Category %s is not one of the four approved categories."
                  .formatted(submitted)));
    }
    return category;
  }
}
