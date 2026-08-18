package org.cfa.qpa.assessment.validation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * One employment record as submitted, before validation.
 *
 * <p>This is the single input shape for both workflows: the typed single-case form and
 * the parsed workbook both produce it, which is what lets the two paths share one
 * assessment engine and return identical results for identical data.
 *
 * <p>Every calculated field is nullable, because "missing" and "unreadable" are
 * outcomes this system must report rather than reject. The {@code raw*} fields keep
 * whatever the submitter actually wrote so a normalised value can always be audited
 * against its source, and {@code parseIssues} carries problems the workbook parser
 * already found — an unreadable date reaches validation as a recorded issue, not as a
 * silent null.
 */
public record SubmittedRecord(
    Integer sourceRowNumber,
    String recordRef,
    String roleTitle,
    String employer,
    LocalDate startDate,
    LocalDate endDate,
    BigDecimal hoursPerWeek,
    BigDecimal relevantProportion,
    String workingArrangement,
    String practiceCategory,
    String description,
    String rawStartDate,
    String rawEndDate,
    String rawHoursPerWeek,
    String rawRelevantProportion,
    String rawPracticeCategory,
    List<RecordIssue> parseIssues) {

  public SubmittedRecord {
    parseIssues = parseIssues == null ? List.of() : List.copyOf(parseIssues);
  }

  /** Starts a builder for a typed single-case submission. */
  public static Builder builder(String recordRef) {
    return new Builder(recordRef);
  }

  /** True when no End Date was supplied, meaning the role is ongoing. */
  public boolean isOngoing() {
    return endDate == null && !hasIssue(org.cfa.qpa.assessment.domain.IssueType.UNPARSEABLE_END_DATE);
  }

  public boolean hasIssue(org.cfa.qpa.assessment.domain.IssueType type) {
    return parseIssues.stream().anyMatch(issue -> issue.type() == type);
  }

  /** Mutable builder; the record has too many optional fields for a usable constructor. */
  public static final class Builder {
    private Integer sourceRowNumber;
    private final String recordRef;
    private String roleTitle;
    private String employer;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal hoursPerWeek;
    private BigDecimal relevantProportion;
    private String workingArrangement;
    private String practiceCategory;
    private String description;
    private String rawStartDate;
    private String rawEndDate;
    private String rawHoursPerWeek;
    private String rawRelevantProportion;
    private String rawPracticeCategory;
    private final List<RecordIssue> parseIssues = new ArrayList<>();

    private Builder(String recordRef) {
      this.recordRef = recordRef;
    }

    public Builder sourceRowNumber(Integer value) {
      this.sourceRowNumber = value;
      return this;
    }

    public Builder roleTitle(String value) {
      this.roleTitle = value;
      return this;
    }

    public Builder employer(String value) {
      this.employer = value;
      return this;
    }

    public Builder startDate(LocalDate value) {
      this.startDate = value;
      return this;
    }

    public Builder endDate(LocalDate value) {
      this.endDate = value;
      return this;
    }

    public Builder hoursPerWeek(BigDecimal value) {
      this.hoursPerWeek = value;
      return this;
    }

    public Builder relevantProportion(BigDecimal value) {
      this.relevantProportion = value;
      return this;
    }

    public Builder workingArrangement(String value) {
      this.workingArrangement = value;
      return this;
    }

    public Builder practiceCategory(String value) {
      this.practiceCategory = value;
      return this;
    }

    public Builder description(String value) {
      this.description = value;
      return this;
    }

    public Builder rawStartDate(String value) {
      this.rawStartDate = value;
      return this;
    }

    public Builder rawEndDate(String value) {
      this.rawEndDate = value;
      return this;
    }

    public Builder rawHoursPerWeek(String value) {
      this.rawHoursPerWeek = value;
      return this;
    }

    public Builder rawRelevantProportion(String value) {
      this.rawRelevantProportion = value;
      return this;
    }

    public Builder rawPracticeCategory(String value) {
      this.rawPracticeCategory = value;
      return this;
    }

    public Builder issue(RecordIssue value) {
      this.parseIssues.add(value);
      return this;
    }

    public SubmittedRecord build() {
      return new SubmittedRecord(
          sourceRowNumber,
          recordRef,
          roleTitle,
          employer,
          startDate,
          endDate,
          hoursPerWeek,
          relevantProportion,
          workingArrangement,
          practiceCategory,
          description,
          rawStartDate,
          rawEndDate,
          rawHoursPerWeek,
          rawRelevantProportion,
          rawPracticeCategory,
          parseIssues);
    }
  }
}
