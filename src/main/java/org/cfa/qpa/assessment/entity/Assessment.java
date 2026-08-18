package org.cfa.qpa.assessment.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;

/**
 * A persisted applicant-level assessment snapshot.
 *
 * <p>Snapshots are immutable by intent: a new submission creates a new row rather than
 * updating an existing one, so a decision already given to an applicant can always be
 * reproduced exactly as it was given. There are deliberately no setters for the
 * calculated fields.
 */
@Entity
@Table(name = "assessments")
public class Assessment {

  @Id
  @Column(name = "assessment_id", nullable = false, updatable = false)
  private UUID assessmentId;

  @Column(name = "created_by_user_id", nullable = false, updatable = false)
  private UUID createdByUserId;

  @Column(name = "bulk_assessment_run_id", updatable = false)
  private UUID bulkAssessmentRunId;

  @Column(name = "applicant_ref", nullable = false, updatable = false, length = 255)
  private String applicantRef;

  @Column(name = "source_type", nullable = false, updatable = false, length = 10)
  private String sourceType;

  @Enumerated(EnumType.STRING)
  @Column(name = "outcome", nullable = false, updatable = false, length = 30)
  private AssessmentOutcome outcome;

  @Column(name = "assessment_date", nullable = false, updatable = false)
  private LocalDate assessmentDate;

  @Column(name = "calculation_version", nullable = false, updatable = false, length = 100)
  private String calculationVersion;

  @Column(name = "qualifying_hours", updatable = false, precision = 14, scale = 2)
  private BigDecimal qualifyingHours;

  @Column(name = "practice_span_months", updatable = false)
  private Integer practiceSpanMonths;

  @Column(name = "direct_qualifying_hours", updatable = false, precision = 14, scale = 2)
  private BigDecimal directQualifyingHours;

  @Column(
      name = "direct_qualifying_hours_proportion",
      updatable = false,
      precision = 7,
      scale = 6)
  private BigDecimal directQualifyingHoursProportion;

  @Column(name = "hours_shortfall", updatable = false, precision = 14, scale = 2)
  private BigDecimal hoursShortfall;

  @Column(name = "months_shortfall", updatable = false)
  private Integer monthsShortfall;

  @Column(name = "record_count", nullable = false, updatable = false)
  private int recordCount;

  @Column(name = "unassessable_record_count", nullable = false, updatable = false)
  private int unassessableRecordCount;

  @Column(name = "submitted_at", nullable = false, updatable = false)
  private OffsetDateTime submittedAt;

  @OneToMany(
      mappedBy = "assessment",
      cascade = CascadeType.ALL,
      orphanRemoval = true,
      fetch = FetchType.LAZY)
  @OrderBy("recordRef ASC")
  private List<EmploymentRecordEntity> employmentRecords = new ArrayList<>();

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "assessment_id", nullable = false)
  @OrderBy("sequenceNumber ASC")
  private List<AssessmentReasonEntity> reasons = new ArrayList<>();

  protected Assessment() {
    // for JPA
  }

  private Assessment(Builder builder) {
    this.assessmentId = builder.assessmentId;
    this.createdByUserId = builder.createdByUserId;
    this.bulkAssessmentRunId = builder.bulkAssessmentRunId;
    this.applicantRef = builder.applicantRef;
    this.sourceType = builder.sourceType;
    this.outcome = builder.outcome;
    this.assessmentDate = builder.assessmentDate;
    this.calculationVersion = builder.calculationVersion;
    this.qualifyingHours = builder.qualifyingHours;
    this.practiceSpanMonths = builder.practiceSpanMonths;
    this.directQualifyingHours = builder.directQualifyingHours;
    this.directQualifyingHoursProportion = builder.directQualifyingHoursProportion;
    this.hoursShortfall = builder.hoursShortfall;
    this.monthsShortfall = builder.monthsShortfall;
    this.recordCount = builder.recordCount;
    this.unassessableRecordCount = builder.unassessableRecordCount;
    this.submittedAt = builder.submittedAt;
  }

  public static Builder builder() {
    return new Builder();
  }

  public void addEmploymentRecord(EmploymentRecordEntity record) {
    record.setAssessment(this);
    employmentRecords.add(record);
  }

  public void addReason(AssessmentReasonEntity reason) {
    reasons.add(reason);
  }

  public UUID getAssessmentId() {
    return assessmentId;
  }

  public UUID getCreatedByUserId() {
    return createdByUserId;
  }

  public UUID getBulkAssessmentRunId() {
    return bulkAssessmentRunId;
  }

  public String getApplicantRef() {
    return applicantRef;
  }

  public String getSourceType() {
    return sourceType;
  }

  public AssessmentOutcome getOutcome() {
    return outcome;
  }

  public LocalDate getAssessmentDate() {
    return assessmentDate;
  }

  public String getCalculationVersion() {
    return calculationVersion;
  }

  public BigDecimal getQualifyingHours() {
    return qualifyingHours;
  }

  public Integer getPracticeSpanMonths() {
    return practiceSpanMonths;
  }

  public BigDecimal getDirectQualifyingHours() {
    return directQualifyingHours;
  }

  public BigDecimal getDirectQualifyingHoursProportion() {
    return directQualifyingHoursProportion;
  }

  public BigDecimal getHoursShortfall() {
    return hoursShortfall;
  }

  public Integer getMonthsShortfall() {
    return monthsShortfall;
  }

  public int getRecordCount() {
    return recordCount;
  }

  public int getUnassessableRecordCount() {
    return unassessableRecordCount;
  }

  public OffsetDateTime getSubmittedAt() {
    return submittedAt;
  }

  public List<EmploymentRecordEntity> getEmploymentRecords() {
    return employmentRecords;
  }

  public List<AssessmentReasonEntity> getReasons() {
    return reasons;
  }

  /** Builder; the entity has too many fields for a readable constructor. */
  public static final class Builder {
    private UUID assessmentId = UUID.randomUUID();
    private UUID createdByUserId;
    private UUID bulkAssessmentRunId;
    private String applicantRef;
    private String sourceType;
    private AssessmentOutcome outcome;
    private LocalDate assessmentDate;
    private String calculationVersion;
    private BigDecimal qualifyingHours;
    private Integer practiceSpanMonths;
    private BigDecimal directQualifyingHours;
    private BigDecimal directQualifyingHoursProportion;
    private BigDecimal hoursShortfall;
    private Integer monthsShortfall;
    private int recordCount;
    private int unassessableRecordCount;
    private OffsetDateTime submittedAt = OffsetDateTime.now();

    public Builder assessmentId(UUID value) {
      this.assessmentId = value;
      return this;
    }

    public Builder createdByUserId(UUID value) {
      this.createdByUserId = value;
      return this;
    }

    public Builder bulkAssessmentRunId(UUID value) {
      this.bulkAssessmentRunId = value;
      return this;
    }

    public Builder applicantRef(String value) {
      this.applicantRef = value;
      return this;
    }

    public Builder sourceType(String value) {
      this.sourceType = value;
      return this;
    }

    public Builder outcome(AssessmentOutcome value) {
      this.outcome = value;
      return this;
    }

    public Builder assessmentDate(LocalDate value) {
      this.assessmentDate = value;
      return this;
    }

    public Builder calculationVersion(String value) {
      this.calculationVersion = value;
      return this;
    }

    public Builder qualifyingHours(BigDecimal value) {
      this.qualifyingHours = value;
      return this;
    }

    public Builder practiceSpanMonths(Integer value) {
      this.practiceSpanMonths = value;
      return this;
    }

    public Builder directQualifyingHours(BigDecimal value) {
      this.directQualifyingHours = value;
      return this;
    }

    public Builder directQualifyingHoursProportion(BigDecimal value) {
      this.directQualifyingHoursProportion = value;
      return this;
    }

    public Builder hoursShortfall(BigDecimal value) {
      this.hoursShortfall = value;
      return this;
    }

    public Builder monthsShortfall(Integer value) {
      this.monthsShortfall = value;
      return this;
    }

    public Builder recordCount(int value) {
      this.recordCount = value;
      return this;
    }

    public Builder unassessableRecordCount(int value) {
      this.unassessableRecordCount = value;
      return this;
    }

    public Builder submittedAt(OffsetDateTime value) {
      this.submittedAt = value;
      return this;
    }

    public Assessment build() {
      return new Assessment(this);
    }
  }
}
