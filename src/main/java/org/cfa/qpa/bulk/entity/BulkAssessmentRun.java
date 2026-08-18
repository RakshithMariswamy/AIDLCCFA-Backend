package org.cfa.qpa.bulk.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One workbook submission and its reconciliation counts.
 *
 * <p>{@code sourceChecksum} is stored so an operator can tell whether two runs came from
 * the same file, which is what makes the determinism requirement checkable in practice
 * rather than only in theory.
 */
@Entity
@Table(name = "bulk_assessment_runs")
public class BulkAssessmentRun {

  @Id
  @Column(name = "bulk_assessment_run_id", nullable = false, updatable = false)
  private UUID bulkAssessmentRunId = UUID.randomUUID();

  @Column(name = "created_by_user_id", nullable = false, updatable = false)
  private UUID createdByUserId;

  @Column(name = "source_file_name", nullable = false, length = 255)
  private String sourceFileName;

  @Column(name = "worksheet_name", nullable = false, length = 255)
  private String worksheetName;

  @Column(name = "source_checksum", length = 64)
  private String sourceChecksum;

  @Column(name = "assessment_date", nullable = false)
  private LocalDate assessmentDate;

  @Column(name = "calculation_version", nullable = false, length = 100)
  private String calculationVersion;

  @Column(name = "source_row_count", nullable = false)
  private int sourceRowCount;

  @Column(name = "employment_record_count", nullable = false)
  private int employmentRecordCount;

  @Column(name = "excluded_row_count", nullable = false)
  private int excludedRowCount;

  @Column(name = "applicant_count", nullable = false)
  private int applicantCount;

  @Column(name = "applicants_assessed_count", nullable = false)
  private int applicantsAssessedCount;

  @Column(name = "applicants_unassessed_count", nullable = false)
  private int applicantsUnassessedCount;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "outcome_counts", nullable = false)
  private Map<String, Integer> outcomeCounts = new LinkedHashMap<>();

  @Column(name = "submitted_at", nullable = false)
  private OffsetDateTime submittedAt = OffsetDateTime.now();

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "bulk_assessment_run_id", nullable = false)
  @OrderBy("sourceRowNumber ASC")
  private List<BulkRunRow> rows = new ArrayList<>();

  protected BulkAssessmentRun() {
    // for JPA
  }

  public BulkAssessmentRun(
      UUID createdByUserId,
      String sourceFileName,
      String worksheetName,
      String sourceChecksum,
      LocalDate assessmentDate,
      String calculationVersion) {
    this.createdByUserId = createdByUserId;
    this.sourceFileName = sourceFileName;
    this.worksheetName = worksheetName;
    this.sourceChecksum = sourceChecksum;
    this.assessmentDate = assessmentDate;
    this.calculationVersion = calculationVersion;
  }

  /** Records the reconciliation figures for the run. */
  public void recordCounts(
      int sourceRowCount,
      int employmentRecordCount,
      int excludedRowCount,
      int applicantCount,
      int applicantsAssessedCount,
      int applicantsUnassessedCount,
      Map<AssessmentOutcome, Integer> outcomeCounts) {
    this.sourceRowCount = sourceRowCount;
    this.employmentRecordCount = employmentRecordCount;
    this.excludedRowCount = excludedRowCount;
    this.applicantCount = applicantCount;
    this.applicantsAssessedCount = applicantsAssessedCount;
    this.applicantsUnassessedCount = applicantsUnassessedCount;

    // Every outcome is present, including zeros, so an operator reading the summary can
    // see that an outcome genuinely did not occur rather than wonder if it is missing.
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (AssessmentOutcome outcome : AssessmentOutcome.values()) {
      counts.put(outcome.name(), outcomeCounts.getOrDefault(outcome, 0));
    }
    this.outcomeCounts = counts;
  }

  public void addRow(BulkRunRow row) {
    rows.add(row);
  }

  public UUID getBulkAssessmentRunId() {
    return bulkAssessmentRunId;
  }

  public UUID getCreatedByUserId() {
    return createdByUserId;
  }

  public String getSourceFileName() {
    return sourceFileName;
  }

  public String getWorksheetName() {
    return worksheetName;
  }

  public String getSourceChecksum() {
    return sourceChecksum;
  }

  public LocalDate getAssessmentDate() {
    return assessmentDate;
  }

  public String getCalculationVersion() {
    return calculationVersion;
  }

  public int getSourceRowCount() {
    return sourceRowCount;
  }

  public int getEmploymentRecordCount() {
    return employmentRecordCount;
  }

  public int getExcludedRowCount() {
    return excludedRowCount;
  }

  public int getApplicantCount() {
    return applicantCount;
  }

  public int getApplicantsAssessedCount() {
    return applicantsAssessedCount;
  }

  public int getApplicantsUnassessedCount() {
    return applicantsUnassessedCount;
  }

  public Map<String, Integer> getOutcomeCounts() {
    return outcomeCounts;
  }

  public OffsetDateTime getSubmittedAt() {
    return submittedAt;
  }

  public List<BulkRunRow> getRows() {
    return rows;
  }
}
