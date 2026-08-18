package org.cfa.qpa.assessment.reason;

/**
 * One ordered, user-readable explanation line persisted with an assessment.
 *
 * @param sequenceNumber display order, starting at 1
 * @param reasonCode stable identifier for the reason, for filtering and reporting
 * @param message the sentence an assessor reads to an applicant
 * @param recordRef the record this reason is about, or null for applicant-level reasons
 */
public record GeneratedReason(
    int sequenceNumber, String reasonCode, String message, String recordRef) {}
