package org.cfa.qpa.assessment;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.cfa.qpa.assessment.calculation.ApplicantAssessment;
import org.cfa.qpa.assessment.calculation.RecordContribution;
import org.cfa.qpa.assessment.entity.Assessment;
import org.cfa.qpa.assessment.entity.AssessmentReasonEntity;
import org.cfa.qpa.assessment.entity.EmploymentRecordEntity;
import org.cfa.qpa.assessment.reason.GeneratedReason;
import org.cfa.qpa.assessment.validation.RecordIssue;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.springframework.stereotype.Service;

/**
 * Turns a calculated assessment into the persistable snapshot.
 *
 * <p>Every submitted record is written, whether it was assessable or not. That is the
 * mechanism behind the no-silent-loss constraint: the stored assessment contains the
 * same number of records the submitter sent, each either with its calculated
 * contribution or with the reason it could not be calculated.
 */
@Service
public class AssessmentPersistenceService {

  public static final String SOURCE_SINGLE = "SINGLE";
  public static final String SOURCE_BULK = "BULK";

  /**
   * Builds the snapshot entity graph.
   *
   * @param assessment the calculated result
   * @param submittedRecords the records exactly as submitted, in submission order
   * @param userId the owner of the assessment
   * @param sourceType {@link #SOURCE_SINGLE} or {@link #SOURCE_BULK}
   * @param bulkRunId the parent run for a bulk assessment, otherwise null
   */
  public Assessment toEntity(
      ApplicantAssessment assessment,
      List<SubmittedRecord> submittedRecords,
      UUID userId,
      String sourceType,
      UUID bulkRunId) {

    Assessment entity =
        Assessment.builder()
            .createdByUserId(userId)
            .bulkAssessmentRunId(bulkRunId)
            .applicantRef(assessment.applicantRef())
            .sourceType(sourceType)
            .outcome(assessment.outcome())
            .assessmentDate(assessment.assessmentDate())
            .calculationVersion(assessment.calculationVersion())
            .qualifyingHours(assessment.qualifyingHours())
            .practiceSpanMonths(assessment.practiceSpanMonths())
            .directQualifyingHours(assessment.directQualifyingHours())
            .directQualifyingHoursProportion(assessment.directQualifyingHoursProportion())
            .hoursShortfall(assessment.hoursShortfall())
            .monthsShortfall(assessment.monthsShortfall())
            .recordCount(assessment.recordCount())
            .unassessableRecordCount(assessment.unassessableRecordCount())
            .build();

    Map<String, RecordContribution> contributionsByRef =
        assessment.contributions().stream()
            .collect(
                Collectors.toMap(
                    RecordContribution::recordRef,
                    contribution -> contribution,
                    (first, second) -> first,
                    LinkedHashMap::new));

    // Issues can name the same record more than once; join them into one message so the
    // schema's "an unassessable record has an issue" invariant holds with full detail.
    Map<String, String> issuesByRef =
        assessment.issues().stream()
            .filter(issue -> issue.recordRef() != null && !issue.recordRef().isBlank())
            .collect(
                Collectors.groupingBy(
                    RecordIssue::recordRef,
                    LinkedHashMap::new,
                    Collectors.mapping(RecordIssue::detail, Collectors.joining(" "))));

    Map<String, UUID> recordIdsByRef = new LinkedHashMap<>();
    int unnamedRecordSequence = 0;

    for (SubmittedRecord submitted : submittedRecords) {
      String ref = submitted.recordRef();
      // A record with no reference still has to be stored, and the schema requires a
      // non-blank value; a placeholder derived from its position keeps it traceable.
      String storedRef =
          ref != null && !ref.isBlank()
              ? ref
              : "UNIDENTIFIED-"
                  + (submitted.sourceRowNumber() != null
                      ? "ROW-" + submitted.sourceRowNumber()
                      : String.valueOf(++unnamedRecordSequence));

      RecordContribution contribution = ref == null ? null : contributionsByRef.get(ref);
      String issue = ref == null ? null : issuesByRef.get(ref);

      EmploymentRecordEntity.Builder builder =
          EmploymentRecordEntity.builder(storedRef)
              .sourceRowNumber(submitted.sourceRowNumber())
              .roleTitle(submitted.roleTitle())
              .employer(submitted.employer())
              .startDate(submitted.startDate())
              .endDate(submitted.endDate())
              .hoursPerWeek(submitted.hoursPerWeek())
              .relevantProportion(submitted.relevantProportion())
              .workingArrangement(submitted.workingArrangement())
              .description(submitted.description())
              .rawStartDate(submitted.rawStartDate())
              .rawEndDate(submitted.rawEndDate())
              .rawHoursPerWeek(submitted.rawHoursPerWeek())
              .rawRelevantProportion(submitted.rawRelevantProportion())
              .rawPracticeCategory(
                  submitted.rawPracticeCategory() != null
                      ? submitted.rawPracticeCategory()
                      : submitted.practiceCategory());

      if (contribution != null) {
        builder
            .practiceCategory(contribution.category().name())
            .categoryWeight(contribution.categoryWeight())
            .effectiveEndDate(
                submitted.endDate() != null ? submitted.endDate() : assessment.assessmentDate())
            .periodDays((int) contribution.periodDays())
            .rawPeriodHours(contribution.rawPeriodHours())
            .creditedPeriodHours(contribution.creditedPeriodHours())
            .qualifyingHours(contribution.qualifyingHours())
            .concurrencyCapped(contribution.concurrencyCapped())
            .cappedHoursRemoved(contribution.cappedHoursRemoved());
      } else {
        builder.unassessable(
            issue != null ? issue : "This record could not be assessed as submitted.");
      }

      EmploymentRecordEntity record = builder.build();
      entity.addEmploymentRecord(record);
      recordIdsByRef.putIfAbsent(storedRef, record.getEmploymentRecordId());
    }

    for (GeneratedReason reason : assessment.reasons()) {
      entity.addReason(
          new AssessmentReasonEntity(
              reason.sequenceNumber(),
              reason.reasonCode(),
              reason.message(),
              reason.recordRef(),
              reason.recordRef() == null ? null : recordIdsByRef.get(reason.recordRef())));
    }

    return entity;
  }
}
