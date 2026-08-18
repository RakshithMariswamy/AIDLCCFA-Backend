package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.reason.GeneratedReason;
import org.cfa.qpa.assessment.validation.RecordIssue;

/**
 * The complete assessment of one applicant: outcome, measures, per-record
 * contributions, issues, and the reasons an assessor reads out.
 *
 * <p>This is what the shared engine returns for both the typed single case and each
 * applicant in a bulk run, which is how identical data is guaranteed to produce
 * identical results in either workflow.
 *
 * @param applicantRef the applicant reference the records were grouped by
 * @param outcome the final outcome after issue precedence is applied
 * @param assessmentDate the date ongoing roles were assessed to
 * @param calculationVersion the rule version that produced this result
 * @param qualifyingHours total qualifying hours; null when nothing was assessable
 * @param practiceSpanMonths whole months of practice; null when nothing was assessable
 * @param directQualifyingHours qualifying hours from direct decision-making work
 * @param directQualifyingHoursProportion direct hours as a fraction of the total
 * @param hoursShortfall hours below the requirement; null when not measured
 * @param monthsShortfall months below the requirement; null when not measured
 * @param contributions one entry per assessable record
 * @param issues every problem found with the submitted records
 * @param reasons ordered, user-readable explanations
 * @param recordCount number of records submitted for this applicant
 * @param unassessableRecordCount how many of those could not be calculated
 */
public record ApplicantAssessment(
    String applicantRef,
    AssessmentOutcome outcome,
    LocalDate assessmentDate,
    String calculationVersion,
    BigDecimal qualifyingHours,
    Integer practiceSpanMonths,
    BigDecimal directQualifyingHours,
    BigDecimal directQualifyingHoursProportion,
    BigDecimal hoursShortfall,
    Integer monthsShortfall,
    List<RecordContribution> contributions,
    List<RecordIssue> issues,
    List<GeneratedReason> reasons,
    int recordCount,
    int unassessableRecordCount) {

  /** True when the outcome reflects unassessable input rather than a measured decision. */
  public boolean isUnassessed() {
    return outcome.isUnassessed();
  }
}
