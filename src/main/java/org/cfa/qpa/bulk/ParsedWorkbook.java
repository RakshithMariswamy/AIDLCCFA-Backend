package org.cfa.qpa.bulk;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.cfa.qpa.assessment.validation.SubmittedRecord;

/**
 * Everything read from an accepted worksheet.
 *
 * <p>{@code rows} accounts for every data row, including the ones that produced no
 * employment record, which is what makes the run reconciliation provable rather than
 * asserted.
 *
 * @param worksheetName the worksheet that was read
 * @param recordsByApplicantRef employment records grouped by {@code Applicant Ref}, in
 *     first-seen order
 * @param rows the classification of every data row
 */
public record ParsedWorkbook(
    String worksheetName,
    Map<String, List<SubmittedRecord>> recordsByApplicantRef,
    List<RowOutcome> rows) {

  public int sourceRowCount() {
    return rows.size();
  }

  public long employmentRecordRowCount() {
    return rows.stream().filter(row -> row.status() == RowStatus.EMPLOYMENT_RECORD).count();
  }

  public long excludedRowCount() {
    return rows.stream().filter(row -> row.status() != RowStatus.EMPLOYMENT_RECORD).count();
  }

  /** Applicant references in a stable order, so repeat runs process identically. */
  public List<String> applicantRefsInOrder() {
    return List.copyOf(new LinkedHashMap<>(recordsByApplicantRef).keySet());
  }

  /**
   * What became of one data row.
   *
   * @param sourceRowNumber the 1-based worksheet row number
   * @param status how the row was classified
   * @param applicantRef the applicant it was grouped under, when it became a record
   * @param recordRef its declared record reference, when it had one
   * @param exclusionReason why it produced no record; required unless it became one
   * @param rawCells the row's cell text, kept for audit
   */
  public record RowOutcome(
      int sourceRowNumber,
      RowStatus status,
      String applicantRef,
      String recordRef,
      String exclusionReason,
      Map<String, String> rawCells) {}

  /** How a data row was classified. Every row gets exactly one of these. */
  public enum RowStatus {
    EMPLOYMENT_RECORD,
    EXCLUDED_BLANK,
    EXCLUDED_TOTALS,
    EXCLUDED_NO_APPLICANT_REF
  }
}
