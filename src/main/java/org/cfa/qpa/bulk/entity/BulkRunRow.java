package org.cfa.qpa.bulk.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One row read from the submitted worksheet and how it was classified.
 *
 * <p>Rows that produced no employment record are stored too, with the reason. That is
 * what makes "no row was silently dropped" a fact the database can demonstrate.
 */
@Entity
@Table(name = "bulk_run_rows")
public class BulkRunRow {

  @Id
  @Column(name = "bulk_run_row_id", nullable = false, updatable = false)
  private UUID bulkRunRowId = UUID.randomUUID();

  @Column(name = "source_row_number", nullable = false)
  private int sourceRowNumber;

  @Column(name = "row_status", nullable = false, length = 30)
  private String rowStatus;

  @Column(name = "applicant_ref", length = 255)
  private String applicantRef;

  @Column(name = "record_ref", length = 255)
  private String recordRef;

  @Column(name = "exclusion_reason")
  private String exclusionReason;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "raw_row", nullable = false)
  private Map<String, String> rawRow = new LinkedHashMap<>();

  protected BulkRunRow() {
    // for JPA
  }

  public BulkRunRow(
      int sourceRowNumber,
      String rowStatus,
      String applicantRef,
      String recordRef,
      String exclusionReason,
      Map<String, String> rawRow) {
    this.sourceRowNumber = sourceRowNumber;
    this.rowStatus = rowStatus;
    this.applicantRef = applicantRef;
    this.recordRef = recordRef;
    this.exclusionReason = exclusionReason;
    // Null cell values are dropped: the JSON audit records what was present.
    this.rawRow = new LinkedHashMap<>();
    if (rawRow != null) {
      rawRow.forEach(
          (key, value) -> {
            if (value != null) {
              this.rawRow.put(key, value);
            }
          });
    }
  }

  public int getSourceRowNumber() {
    return sourceRowNumber;
  }

  public String getRowStatus() {
    return rowStatus;
  }

  public String getApplicantRef() {
    return applicantRef;
  }

  public String getRecordRef() {
    return recordRef;
  }

  public String getExclusionReason() {
    return exclusionReason;
  }

  public Map<String, String> getRawRow() {
    return rawRow;
  }
}
