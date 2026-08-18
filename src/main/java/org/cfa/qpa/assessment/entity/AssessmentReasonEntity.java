package org.cfa.qpa.assessment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * One persisted explanation line.
 *
 * <p>{@code recordRef} is stored alongside the record's foreign key on purpose: the key
 * is set to null if the record row is ever removed, and the reference keeps the message
 * meaningful regardless.
 */
@Entity
@Table(name = "assessment_reasons")
public class AssessmentReasonEntity {

  @Id
  @Column(name = "assessment_reason_id", nullable = false, updatable = false)
  private UUID assessmentReasonId = UUID.randomUUID();

  @Column(name = "employment_record_id")
  private UUID employmentRecordId;

  @Column(name = "sequence_number", nullable = false)
  private int sequenceNumber;

  @Column(name = "reason_code", nullable = false, length = 100)
  private String reasonCode;

  @Column(name = "record_ref", length = 255)
  private String recordRef;

  @Column(name = "message", nullable = false)
  private String message;

  protected AssessmentReasonEntity() {
    // for JPA
  }

  public AssessmentReasonEntity(
      int sequenceNumber,
      String reasonCode,
      String message,
      String recordRef,
      UUID employmentRecordId) {
    this.sequenceNumber = sequenceNumber;
    this.reasonCode = reasonCode;
    this.message = message;
    this.recordRef = recordRef;
    this.employmentRecordId = employmentRecordId;
  }

  public int getSequenceNumber() {
    return sequenceNumber;
  }

  public String getReasonCode() {
    return reasonCode;
  }

  public String getRecordRef() {
    return recordRef;
  }

  public String getMessage() {
    return message;
  }

  public UUID getEmploymentRecordId() {
    return employmentRecordId;
  }
}
