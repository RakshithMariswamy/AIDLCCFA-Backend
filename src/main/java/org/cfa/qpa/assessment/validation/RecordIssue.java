package org.cfa.qpa.assessment.validation;

import org.cfa.qpa.assessment.domain.IssueType;

/**
 * A problem found with one submitted employment record.
 *
 * <p>{@code recordRef} may be null only when the reference itself is missing; in that
 * case {@code sourceRowNumber} identifies the row so an operator can still find it in
 * the submitted workbook. Between them, every issue is always traceable back to
 * something the submitter can locate.
 *
 * @param recordRef the declared record reference, or null when it is missing
 * @param sourceRowNumber the workbook row this record came from, or null for a typed
 *     single-case submission
 * @param type what is wrong
 * @param detail the message shown to an assessor, defaulting to the type's message
 */
public record RecordIssue(
    String recordRef, Integer sourceRowNumber, IssueType type, String detail) {

  public static RecordIssue of(String recordRef, Integer sourceRowNumber, IssueType type) {
    return new RecordIssue(recordRef, sourceRowNumber, type, type.defaultMessage());
  }

  public static RecordIssue of(
      String recordRef, Integer sourceRowNumber, IssueType type, String detail) {
    return new RecordIssue(recordRef, sourceRowNumber, type, detail);
  }

  /** How this record is identified in a reason message. */
  public String identifier() {
    if (recordRef != null && !recordRef.isBlank()) {
      return "Record Ref " + recordRef;
    }
    return sourceRowNumber != null ? "workbook row " + sourceRowNumber : "an unidentified record";
  }
}
