package org.cfa.qpa.assessment;

import java.util.List;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.cfa.qpa.assessment.dto.AssessmentDtos;
import org.cfa.qpa.assessment.entity.Assessment;
import org.cfa.qpa.assessment.entity.AssessmentReasonEntity;
import org.cfa.qpa.assessment.entity.EmploymentRecordEntity;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.springframework.stereotype.Component;

/**
 * Maps persisted snapshots to API responses, and typed form input to the engine's
 * submission shape.
 *
 * <p>Responses are built from the stored snapshot rather than from a recalculation, so a
 * decision that has already been given to an applicant reads back exactly as it was
 * given even if the rules have since changed.
 */
@Component
public class AssessmentMapper {

  public AssessmentDtos.AssessmentResponse toResponse(Assessment entity) {
    return new AssessmentDtos.AssessmentResponse(
        entity.getAssessmentId(),
        entity.getApplicantRef(),
        entity.getSourceType(),
        entity.getBulkAssessmentRunId(),
        entity.getOutcome().name(),
        entity.getOutcome().label(),
        entity.getAssessmentDate(),
        entity.getCalculationVersion(),
        entity.getSubmittedAt(),
        toSummary(entity),
        entity.getEmploymentRecords().stream().map(this::toRecordDto).toList(),
        entity.getReasons().stream().map(this::toReasonDto).toList());
  }

  public AssessmentDtos.SummaryDto toSummary(Assessment entity) {
    return new AssessmentDtos.SummaryDto(
        entity.getQualifyingHours(),
        AssessmentPolicy.REQUIRED_QUALIFYING_HOURS,
        entity.getHoursShortfall(),
        entity.getPracticeSpanMonths(),
        AssessmentPolicy.REQUIRED_PRACTICE_SPAN_MONTHS,
        entity.getMonthsShortfall(),
        entity.getDirectQualifyingHours(),
        entity.getDirectQualifyingHoursProportion(),
        AssessmentPolicy.REQUIRED_DIRECT_PROPORTION,
        entity.getRecordCount(),
        entity.getUnassessableRecordCount());
  }

  private AssessmentDtos.RecordDto toRecordDto(EmploymentRecordEntity record) {
    return new AssessmentDtos.RecordDto(
        record.getRecordRef(),
        record.getSourceRowNumber(),
        record.getRoleTitle(),
        record.getEmployer(),
        record.getStartDate(),
        record.getEndDate(),
        record.getEffectiveEndDate(),
        record.getHoursPerWeek(),
        record.getRelevantProportion(),
        record.getWorkingArrangement(),
        record.getPracticeCategory(),
        record.getCategoryWeight(),
        record.getDescription(),
        record.getPeriodDays(),
        record.getRawPeriodHours(),
        record.getCreditedPeriodHours(),
        record.getQualifyingHours(),
        record.isConcurrencyCapped(),
        record.getCappedHoursRemoved(),
        record.isUnassessable(),
        record.getUnassessableIssue());
  }

  private AssessmentDtos.ReasonDto toReasonDto(AssessmentReasonEntity reason) {
    return new AssessmentDtos.ReasonDto(
        reason.getSequenceNumber(),
        reason.getReasonCode(),
        reason.getMessage(),
        reason.getRecordRef());
  }

  public AssessmentDtos.AssessmentListItemDto toListItem(Assessment entity) {
    return new AssessmentDtos.AssessmentListItemDto(
        entity.getAssessmentId(),
        entity.getApplicantRef(),
        entity.getSourceType(),
        entity.getBulkAssessmentRunId(),
        entity.getOutcome().name(),
        entity.getOutcome().label(),
        entity.getQualifyingHours(),
        entity.getPracticeSpanMonths(),
        entity.getDirectQualifyingHoursProportion(),
        entity.getAssessmentDate(),
        entity.getSubmittedAt());
  }

  /** Converts typed form input into the engine's submission shape. */
  public List<SubmittedRecord> toSubmittedRecords(
      List<AssessmentDtos.EmploymentRecordInput> inputs) {
    return inputs.stream()
        .map(
            input ->
                SubmittedRecord.builder(input.recordRef())
                    .roleTitle(input.roleTitle())
                    .employer(input.employer())
                    .startDate(input.startDate())
                    .endDate(input.endDate())
                    .hoursPerWeek(input.hoursPerWeek())
                    .relevantProportion(input.relevantProportion())
                    .workingArrangement(input.workingArrangement())
                    .practiceCategory(input.practiceCategory())
                    .description(input.description())
                    .build())
        .toList();
  }

  /** Parses an outcome filter value, rejecting anything not an approved outcome. */
  public AssessmentOutcome parseOutcome(String value) {
    try {
      return AssessmentOutcome.valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("outcome must be one of the six approved outcomes");
    }
  }
}
