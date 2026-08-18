package org.cfa.qpa.bulk.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Response bodies for the bulk workbook endpoints. */
public final class BulkDtos {

  private BulkDtos() {}

  /** The result of a completed run. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record BulkRunResponse(
      UUID bulkAssessmentRunId,
      String sourceFileName,
      String worksheetName,
      String sourceChecksum,
      LocalDate assessmentDate,
      String calculationVersion,
      OffsetDateTime submittedAt,
      ReconciliationDto reconciliation,
      List<ApplicantSummaryDto> assessments) {}

  /**
   * The AC-14 reconciliation counts.
   *
   * @param recordsReceived every data row read from the worksheet
   * @param employmentRecords rows that became an employment record
   * @param excludedRows rows explicitly excluded as non-record rows
   * @param rowsReconcile true when {@code recordsReceived} equals the sum of the two
   *     above, which is the guarantee that no row was dropped
   * @param applicantCount distinct applicant references found
   * @param applicantsAssessed applicants that received a measured outcome
   * @param applicantsUnassessed applicants that could not be assessed
   * @param outcomeCounts count per outcome, including zeros
   * @param excludedRowDetail every excluded row with its reason
   */
  public record ReconciliationDto(
      int recordsReceived,
      int employmentRecords,
      int excludedRows,
      boolean rowsReconcile,
      int applicantCount,
      int applicantsAssessed,
      int applicantsUnassessed,
      Map<String, Integer> outcomeCounts,
      List<ExcludedRowDto> excludedRowDetail) {}

  public record ExcludedRowDto(int sourceRowNumber, String rowStatus, String exclusionReason) {}

  /** One applicant's outcome within a run. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ApplicantSummaryDto(
      UUID assessmentId,
      String applicantRef,
      String outcome,
      String outcomeLabel,
      BigDecimal qualifyingHours,
      Integer practiceSpanMonths,
      BigDecimal directQualifyingHoursProportion,
      BigDecimal hoursShortfall,
      Integer monthsShortfall,
      int recordCount,
      int unassessableRecordCount,
      int reasonCount,
      boolean concurrencyCapped) {}

  /** A recorded problem with one row, for the issues view. */
  public record RunIssueDto(
      String applicantRef,
      String recordRef,
      Integer sourceRowNumber,
      String issue) {}
}
