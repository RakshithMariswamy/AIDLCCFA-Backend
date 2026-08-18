package org.cfa.qpa.assessment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Request and response bodies for the assessment endpoints. */
public final class AssessmentDtos {

  private AssessmentDtos() {}

  /**
   * A single-case submission.
   *
   * <p>{@code assessmentDate} is accepted explicitly so a caller can reproduce a prior
   * result exactly, including one produced by a bulk run. It defaults to today when
   * omitted.
   */
  public record SingleAssessmentRequest(
      @Schema(example = "APP-10001")
          @NotBlank(message = "Applicant Ref is required.")
          @Size(max = 255, message = "Applicant Ref must be at most 255 characters.")
          String applicantRef,
      @Schema(description = "Date ongoing roles are assessed up to. Defaults to today.")
          LocalDate assessmentDate,
      @NotEmpty(message = "At least one employment record is required.")
          @Size(max = 200, message = "At most 200 employment records may be submitted at once.")
          @Valid
          List<EmploymentRecordInput> employmentRecords) {}

  /**
   * One employment record as typed into the form.
   *
   * <p>Only {@code recordRef} is structurally required. Everything else is validated by
   * the assessment engine, which reports a missing or impossible value as an assessment
   * issue rather than rejecting the submission — the applicant still gets a result that
   * names what was wrong.
   */
  public record EmploymentRecordInput(
      @Schema(example = "REC-10001")
          @NotBlank(message = "Record Ref is required.")
          @Size(max = 255, message = "Record Ref must be at most 255 characters.")
          String recordRef,
      @Size(max = 500) String roleTitle,
      @Size(max = 500) String employer,
      LocalDate startDate,
      @Schema(description = "Blank means the role is ongoing.") LocalDate endDate,
      @DecimalMin(value = "0", message = "Hours Per Week must not be negative.")
          @DecimalMax(value = "10000", message = "Hours Per Week is implausibly large.")
          BigDecimal hoursPerWeek,
      @DecimalMin(value = "0", message = "Relevant Proportion must be between 0 and 1.")
          @DecimalMax(value = "1", message = "Relevant Proportion must be between 0 and 1.")
          BigDecimal relevantProportion,
      @Size(max = 255) String workingArrangement,
      @Schema(
              example = "INVESTMENT_SUPPORT_AND_ANALYSIS",
              allowableValues = {
                "DIRECT_INVESTMENT_DECISION_MAKING",
                "INVESTMENT_SUPPORT_AND_ANALYSIS",
                "ACADEMIC_TEACHING_AND_RESEARCH",
                "UNRELATED_ACTIVITY"
              })
          String practiceCategory,
      @Size(max = 10000) String description) {}

  /** A full assessment result. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record AssessmentResponse(
      UUID assessmentId,
      String applicantRef,
      String sourceType,
      UUID bulkAssessmentRunId,
      String outcome,
      String outcomeLabel,
      LocalDate assessmentDate,
      String calculationVersion,
      OffsetDateTime submittedAt,
      SummaryDto summary,
      List<RecordDto> employmentRecords,
      List<ReasonDto> reasons) {}

  /** Calculated measures alongside the thresholds they were compared with. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record SummaryDto(
      BigDecimal qualifyingHours,
      BigDecimal requiredQualifyingHours,
      BigDecimal hoursShortfall,
      Integer practiceSpanMonths,
      Integer requiredPracticeSpanMonths,
      Integer monthsShortfall,
      BigDecimal directQualifyingHours,
      BigDecimal directQualifyingHoursProportion,
      BigDecimal requiredDirectQualifyingHoursProportion,
      int recordCount,
      int unassessableRecordCount) {}

  /** One record's stored values and its contribution. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record RecordDto(
      String recordRef,
      Integer sourceRowNumber,
      String roleTitle,
      String employer,
      LocalDate startDate,
      LocalDate endDate,
      LocalDate effectiveEndDate,
      BigDecimal hoursPerWeek,
      BigDecimal relevantProportion,
      String workingArrangement,
      String practiceCategory,
      BigDecimal categoryWeight,
      String description,
      Integer periodDays,
      BigDecimal rawPeriodHours,
      BigDecimal creditedPeriodHours,
      BigDecimal qualifyingHours,
      boolean concurrencyCapped,
      BigDecimal cappedHoursRemoved,
      boolean unassessable,
      String unassessableIssue) {}

  /** One explanation line. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ReasonDto(int sequenceNumber, String reasonCode, String message, String recordRef) {}

  /** One row in the assessment history list. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record AssessmentListItemDto(
      UUID assessmentId,
      String applicantRef,
      String sourceType,
      UUID bulkAssessmentRunId,
      String outcome,
      String outcomeLabel,
      BigDecimal qualifyingHours,
      Integer practiceSpanMonths,
      BigDecimal directQualifyingHoursProportion,
      LocalDate assessmentDate,
      OffsetDateTime submittedAt) {}

  /** A page of results with its paging metadata. */
  public record PagedResponse<T>(List<T> items, PageDto page) {}

  public record PageDto(int number, int size, long totalItems, int totalPages) {}

  /** Pagination bounds shared by the list endpoints. */
  public static final class Paging {
    public static final int DEFAULT_SIZE = 25;
    public static final int MAX_SIZE = 100;

    private Paging() {}

    @NotNull
    public static int clampSize(Integer requested) {
      if (requested == null) {
        return DEFAULT_SIZE;
      }
      if (requested < 1) {
        throw new IllegalArgumentException("size must be at least 1");
      }
      return Math.min(requested, MAX_SIZE);
    }

    public static int requirePage(Integer requested) {
      if (requested == null) {
        return 0;
      }
      if (requested < 0) {
        throw new IllegalArgumentException("page must be zero or greater");
      }
      return requested;
    }
  }
}
