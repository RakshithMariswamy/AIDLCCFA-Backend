package org.cfa.qpa.assessment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A submitted employment record, stored as part of an assessment snapshot.
 *
 * <p>Both the declared values and the raw text the submitter wrote are kept, so a
 * normalised date or category can always be checked against its source. Records that
 * could not be assessed are stored here too, flagged with the reason.
 */
@Entity
@Table(name = "employment_records")
public class EmploymentRecordEntity {

  @Id
  @Column(name = "employment_record_id", nullable = false, updatable = false)
  private UUID employmentRecordId = UUID.randomUUID();

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "assessment_id", nullable = false, updatable = false)
  private Assessment assessment;

  @Column(name = "source_row_number")
  private Integer sourceRowNumber;

  @Column(name = "record_ref", nullable = false, length = 255)
  private String recordRef;

  @Column(name = "role_title", length = 500)
  private String roleTitle;

  @Column(name = "employer", length = 500)
  private String employer;

  @Column(name = "start_date")
  private LocalDate startDate;

  @Column(name = "end_date")
  private LocalDate endDate;

  @Column(name = "effective_end_date")
  private LocalDate effectiveEndDate;

  @Column(name = "hours_per_week", precision = 8, scale = 2)
  private BigDecimal hoursPerWeek;

  @Column(name = "relevant_proportion", precision = 5, scale = 4)
  private BigDecimal relevantProportion;

  @Column(name = "working_arrangement", length = 255)
  private String workingArrangement;

  @Column(name = "practice_category", length = 50)
  private String practiceCategory;

  @Column(name = "category_weight", precision = 4, scale = 3)
  private BigDecimal categoryWeight;

  @Column(name = "description")
  private String description;

  @Column(name = "raw_start_date", length = 255)
  private String rawStartDate;

  @Column(name = "raw_end_date", length = 255)
  private String rawEndDate;

  @Column(name = "raw_hours_per_week", length = 255)
  private String rawHoursPerWeek;

  @Column(name = "raw_relevant_proportion", length = 255)
  private String rawRelevantProportion;

  @Column(name = "raw_practice_category", length = 255)
  private String rawPracticeCategory;

  @Column(name = "period_days")
  private Integer periodDays;

  @Column(name = "raw_period_hours", precision = 14, scale = 2)
  private BigDecimal rawPeriodHours;

  @Column(name = "credited_period_hours", precision = 14, scale = 2)
  private BigDecimal creditedPeriodHours;

  @Column(name = "qualifying_hours", precision = 14, scale = 2)
  private BigDecimal qualifyingHours;

  @Column(name = "is_concurrency_capped", nullable = false)
  private boolean concurrencyCapped;

  @Column(name = "capped_hours_removed", precision = 14, scale = 2)
  private BigDecimal cappedHoursRemoved;

  @Column(name = "is_unassessable", nullable = false)
  private boolean unassessable;

  @Column(name = "unassessable_issue")
  private String unassessableIssue;

  protected EmploymentRecordEntity() {
    // for JPA
  }

  public static Builder builder(String recordRef) {
    return new Builder(recordRef);
  }

  void setAssessment(Assessment assessment) {
    this.assessment = assessment;
  }

  public UUID getEmploymentRecordId() {
    return employmentRecordId;
  }

  public Integer getSourceRowNumber() {
    return sourceRowNumber;
  }

  public String getRecordRef() {
    return recordRef;
  }

  public String getRoleTitle() {
    return roleTitle;
  }

  public String getEmployer() {
    return employer;
  }

  public LocalDate getStartDate() {
    return startDate;
  }

  public LocalDate getEndDate() {
    return endDate;
  }

  public LocalDate getEffectiveEndDate() {
    return effectiveEndDate;
  }

  public BigDecimal getHoursPerWeek() {
    return hoursPerWeek;
  }

  public BigDecimal getRelevantProportion() {
    return relevantProportion;
  }

  public String getWorkingArrangement() {
    return workingArrangement;
  }

  public String getPracticeCategory() {
    return practiceCategory;
  }

  public BigDecimal getCategoryWeight() {
    return categoryWeight;
  }

  public String getDescription() {
    return description;
  }

  public String getRawStartDate() {
    return rawStartDate;
  }

  public String getRawEndDate() {
    return rawEndDate;
  }

  public String getRawHoursPerWeek() {
    return rawHoursPerWeek;
  }

  public String getRawPracticeCategory() {
    return rawPracticeCategory;
  }

  public Integer getPeriodDays() {
    return periodDays;
  }

  public BigDecimal getRawPeriodHours() {
    return rawPeriodHours;
  }

  public BigDecimal getCreditedPeriodHours() {
    return creditedPeriodHours;
  }

  public BigDecimal getQualifyingHours() {
    return qualifyingHours;
  }

  public boolean isConcurrencyCapped() {
    return concurrencyCapped;
  }

  public BigDecimal getCappedHoursRemoved() {
    return cappedHoursRemoved;
  }

  public boolean isUnassessable() {
    return unassessable;
  }

  public String getUnassessableIssue() {
    return unassessableIssue;
  }

  /** Builder for the snapshot row. */
  public static final class Builder {
    private final EmploymentRecordEntity entity = new EmploymentRecordEntity();

    private Builder(String recordRef) {
      entity.recordRef = recordRef;
    }

    public Builder sourceRowNumber(Integer value) {
      entity.sourceRowNumber = value;
      return this;
    }

    public Builder roleTitle(String value) {
      entity.roleTitle = value;
      return this;
    }

    public Builder employer(String value) {
      entity.employer = value;
      return this;
    }

    public Builder startDate(LocalDate value) {
      entity.startDate = value;
      return this;
    }

    public Builder endDate(LocalDate value) {
      entity.endDate = value;
      return this;
    }

    public Builder effectiveEndDate(LocalDate value) {
      entity.effectiveEndDate = value;
      return this;
    }

    public Builder hoursPerWeek(BigDecimal value) {
      entity.hoursPerWeek = value;
      return this;
    }

    public Builder relevantProportion(BigDecimal value) {
      entity.relevantProportion = value;
      return this;
    }

    public Builder workingArrangement(String value) {
      entity.workingArrangement = value;
      return this;
    }

    public Builder practiceCategory(String value) {
      entity.practiceCategory = value;
      return this;
    }

    public Builder categoryWeight(BigDecimal value) {
      entity.categoryWeight = value;
      return this;
    }

    public Builder description(String value) {
      entity.description = value;
      return this;
    }

    public Builder rawStartDate(String value) {
      entity.rawStartDate = value;
      return this;
    }

    public Builder rawEndDate(String value) {
      entity.rawEndDate = value;
      return this;
    }

    public Builder rawHoursPerWeek(String value) {
      entity.rawHoursPerWeek = value;
      return this;
    }

    public Builder rawRelevantProportion(String value) {
      entity.rawRelevantProportion = value;
      return this;
    }

    public Builder rawPracticeCategory(String value) {
      entity.rawPracticeCategory = value;
      return this;
    }

    public Builder periodDays(Integer value) {
      entity.periodDays = value;
      return this;
    }

    public Builder rawPeriodHours(BigDecimal value) {
      entity.rawPeriodHours = value;
      return this;
    }

    public Builder creditedPeriodHours(BigDecimal value) {
      entity.creditedPeriodHours = value;
      return this;
    }

    public Builder qualifyingHours(BigDecimal value) {
      entity.qualifyingHours = value;
      return this;
    }

    public Builder concurrencyCapped(boolean value) {
      entity.concurrencyCapped = value;
      return this;
    }

    public Builder cappedHoursRemoved(BigDecimal value) {
      entity.cappedHoursRemoved = value;
      return this;
    }

    /** Flags the record as unassessable; the issue text is required by the schema. */
    public Builder unassessable(String issue) {
      entity.unassessable = true;
      entity.unassessableIssue = issue;
      return this;
    }

    public EmploymentRecordEntity build() {
      return entity;
    }
  }
}
