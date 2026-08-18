package org.cfa.qpa.common;

/**
 * The uploaded workbook could not be accepted at all — a missing worksheet, missing
 * required columns, or no usable applicant grouping. Maps to 422.
 *
 * <p>This is deliberately narrow. Problems with individual <em>rows</em> are never
 * rejections: they are recorded against the run and reported as assessment issues.
 */
public class WorkbookRejectedException extends RuntimeException {
  public WorkbookRejectedException(String message) {
    super(message);
  }

  public WorkbookRejectedException(String message, Throwable cause) {
    super(message, cause);
  }
}
