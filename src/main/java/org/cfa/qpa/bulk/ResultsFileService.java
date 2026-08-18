package org.cfa.qpa.bulk;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.cfa.qpa.assessment.entity.Assessment;
import org.cfa.qpa.assessment.entity.AssessmentReasonEntity;
import org.cfa.qpa.assessment.entity.EmploymentRecordEntity;
import org.cfa.qpa.assessment.repo.AssessmentRepository;
import org.cfa.qpa.bulk.entity.BulkAssessmentRun;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the operational results file: exactly one row per applicant.
 *
 * <p>CSV, because Operations work the batch in a spreadsheet and the results-file format
 * is an unresolved question (OQ-08). It is generated from the persisted snapshot, so
 * downloading the same run twice produces byte-identical output.
 *
 * <p>Per-record contributions and reasons are packed into single cells rather than spread
 * over extra rows, because the requirement is one row per applicant and Operations sort
 * and filter the file by applicant.
 */
@Service
public class ResultsFileService {

  private static final char DELIMITER = ',';
  private static final String LINE_END = "\r\n";

  private static final List<String> HEADERS =
      List.of(
          "Applicant Ref",
          "Outcome",
          "Assessment Date",
          "Total Qualifying Hours",
          "Required Qualifying Hours",
          "Qualifying Hours Shortfall",
          "Practice Span Months",
          "Required Practice Span Months",
          "Practice Span Shortfall Months",
          "Direct Qualifying Hours",
          "Direct Decision-Making Proportion",
          "Required Direct Proportion",
          "Record Count",
          "Unassessable Record Count",
          "Concurrency Capping Applied",
          "Record Contributions",
          "Failed Rules And Shortfalls",
          "Reasons",
          "Calculation Version",
          "Assessment Id");

  private final AssessmentRepository assessmentRepository;
  private final WorkbookImportService importService;

  public ResultsFileService(
      AssessmentRepository assessmentRepository, WorkbookImportService importService) {
    this.assessmentRepository = assessmentRepository;
    this.importService = importService;
  }

  /** Generates the CSV for a run the caller owns. */
  @Transactional(readOnly = true)
  public ResultsFile generate(UUID runId, UUID userId) {
    BulkAssessmentRun run = importService.requireRun(runId, userId);
    List<Assessment> assessments =
        assessmentRepository.findByBulkAssessmentRunIdOrderByApplicantRef(runId);

    StringBuilder csv = new StringBuilder();
    csv.append(String.join(String.valueOf(DELIMITER), HEADERS)).append(LINE_END);

    for (Assessment assessment : assessments) {
      csv.append(toRow(assessment)).append(LINE_END);
    }

    String fileName =
        "qpa-bulk-results-%s.csv".formatted(run.getBulkAssessmentRunId().toString().substring(0, 8));
    return new ResultsFile(fileName, csv.toString());
  }

  private String toRow(Assessment assessment) {
    return String.join(
        String.valueOf(DELIMITER),
        List.of(
            escape(assessment.getApplicantRef()),
            escape(assessment.getOutcome().label()),
            escape(String.valueOf(assessment.getAssessmentDate())),
            number(assessment.getQualifyingHours()),
            number(AssessmentPolicy.REQUIRED_QUALIFYING_HOURS),
            number(assessment.getHoursShortfall()),
            number(assessment.getPracticeSpanMonths()),
            String.valueOf(AssessmentPolicy.REQUIRED_PRACTICE_SPAN_MONTHS),
            number(assessment.getMonthsShortfall()),
            number(assessment.getDirectQualifyingHours()),
            number(assessment.getDirectQualifyingHoursProportion()),
            number(AssessmentPolicy.REQUIRED_DIRECT_PROPORTION),
            String.valueOf(assessment.getRecordCount()),
            String.valueOf(assessment.getUnassessableRecordCount()),
            escape(cappingApplied(assessment) ? "Yes" : "No"),
            escape(contributions(assessment)),
            escape(failedRules(assessment)),
            escape(reasons(assessment)),
            escape(assessment.getCalculationVersion()),
            escape(assessment.getAssessmentId().toString())));
  }

  private boolean cappingApplied(Assessment assessment) {
    return assessment.getEmploymentRecords().stream()
        .anyMatch(EmploymentRecordEntity::isConcurrencyCapped);
  }

  /** One readable clause per record, including the ones that contributed nothing. */
  private String contributions(Assessment assessment) {
    return assessment.getEmploymentRecords().stream()
        .map(
            record -> {
              if (record.isUnassessable()) {
                return "%s: not assessable (%s)"
                    .formatted(record.getRecordRef(), record.getUnassessableIssue());
              }
              StringBuilder clause = new StringBuilder();
              clause
                  .append(record.getRecordRef())
                  .append(": ")
                  .append(plain(record.getQualifyingHours()))
                  .append(" qualifying hours from ")
                  .append(plain(record.getCreditedPeriodHours()))
                  .append(" credited hours, category ")
                  .append(record.getPracticeCategory())
                  .append(" at weight ")
                  .append(plain(record.getCategoryWeight()))
                  .append(", relevant proportion ")
                  .append(plain(record.getRelevantProportion()));
              if (record.isConcurrencyCapped()) {
                clause
                    .append(" (concurrent-hours cap removed ")
                    .append(plain(record.getCappedHoursRemoved()))
                    .append(" hours)");
              }
              return clause.toString();
            })
        .collect(Collectors.joining(" | "));
  }

  /** Every failed threshold with its numeric shortfall. */
  private String failedRules(Assessment assessment) {
    List<String> failures = new java.util.ArrayList<>();

    if (assessment.getHoursShortfall() != null
        && assessment.getHoursShortfall().signum() > 0) {
      failures.add(
          "Qualifying hours short by %s (%s of %s)"
              .formatted(
                  plain(assessment.getHoursShortfall()),
                  plain(assessment.getQualifyingHours()),
                  plain(AssessmentPolicy.REQUIRED_QUALIFYING_HOURS)));
    }
    if (assessment.getMonthsShortfall() != null && assessment.getMonthsShortfall() > 0) {
      failures.add(
          "Practice span short by %d months (%d of %d)"
              .formatted(
                  assessment.getMonthsShortfall(),
                  assessment.getPracticeSpanMonths(),
                  AssessmentPolicy.REQUIRED_PRACTICE_SPAN_MONTHS));
    }
    BigDecimal proportion = assessment.getDirectQualifyingHoursProportion();
    if (proportion != null
        && proportion.compareTo(AssessmentPolicy.REQUIRED_DIRECT_PROPORTION) < 0) {
      failures.add(
          "Direct decision-making proportion %s below required %s"
              .formatted(plain(proportion), plain(AssessmentPolicy.REQUIRED_DIRECT_PROPORTION)));
    }
    if (assessment.getUnassessableRecordCount() > 0) {
      failures.add(
          "%d record(s) could not be assessed".formatted(assessment.getUnassessableRecordCount()));
    }
    return failures.isEmpty() ? "None" : String.join(" | ", failures);
  }

  private String reasons(Assessment assessment) {
    return assessment.getReasons().stream()
        .map(AssessmentReasonEntity::getMessage)
        .collect(Collectors.joining(" | "));
  }

  private String number(BigDecimal value) {
    return value == null ? "" : value.toPlainString();
  }

  private String number(Integer value) {
    return value == null ? "" : String.valueOf(value);
  }

  private String plain(BigDecimal value) {
    return value == null ? "not calculated" : value.stripTrailingZeros().toPlainString();
  }

  /**
   * Quotes a CSV field.
   *
   * <p>A leading {@code = + - @} is prefixed with an apostrophe: spreadsheet software
   * treats those as the start of a formula, so a value taken from the submitted workbook
   * could otherwise execute when the results file is opened.
   */
  private String escape(String value) {
    if (value == null) {
      return "";
    }
    String safe = value;
    if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) {
      safe = "'" + safe;
    }
    return '"' + safe.replace("\"", "\"\"") + '"';
  }

  /**
   * A generated results file.
   *
   * @param fileName suggested download name
   * @param csv the file body
   */
  public record ResultsFile(String fileName, String csv) {}
}
