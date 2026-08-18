package org.cfa.qpa.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Builds .xlsx fixtures with the characteristics of the real weekly export.
 *
 * <p>The supplied workbook is known to contain blank joined-export rows, a hand-added
 * totals row, dates in several formats, numbers stored as text, and category spelling
 * variations. Generating those deliberately is what makes the parser tests meaningful.
 */
public final class WorkbookFixture {

  public static final List<String> HEADERS =
      List.of(
          "Applicant Ref",
          "Record Ref",
          "Role Title",
          "Employer",
          "Start Date",
          "End Date",
          "Hours Per Week",
          "Relevant Proportion",
          "Working Arrangement",
          "Practice Category",
          "Description");

  private final String sheetName;
  private final List<List<Object>> rows = new ArrayList<>();

  private WorkbookFixture(String sheetName) {
    this.sheetName = sheetName;
  }

  public static WorkbookFixture withSheet(String sheetName) {
    return new WorkbookFixture(sheetName);
  }

  public static WorkbookFixture employmentRecords() {
    return new WorkbookFixture("EmploymentRecords");
  }

  /** Adds a row. A null cell is left blank; a {@code Double} becomes a numeric cell. */
  public WorkbookFixture row(Object... cells) {
    rows.add(java.util.Arrays.asList(cells));
    return this;
  }

  /** Adds a fully valid, comfortably qualifying applicant record. */
  public WorkbookFixture qualifyingRecord(String applicantRef, String recordRef) {
    return row(
        applicantRef,
        recordRef,
        "Portfolio Manager",
        "Example Capital Ltd",
        "2018-01-01",
        "2023-12-31",
        "40",
        "1",
        "Full-time",
        "Direct investment decision-making",
        "Portfolio decisions.");
  }

  /** A blank row, as produced by the joined export. */
  public WorkbookFixture blankRow() {
    return row(null, null, null, null, null, null, null, null, null, null, null);
  }

  /** The hand-added summary row at the bottom of the export. */
  public WorkbookFixture totalsRow() {
    return row("TOTAL", null, null, null, null, null, "320", null, null, null, null);
  }

  /** Serialises to .xlsx bytes. */
  public byte[] build() {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {

      Sheet sheet = workbook.createSheet(sheetName);
      CreationHelper helper = workbook.getCreationHelper();
      CellStyle dateStyle = workbook.createCellStyle();
      dateStyle.setDataFormat(helper.createDataFormat().getFormat("yyyy-mm-dd"));

      Row header = sheet.createRow(0);
      for (int i = 0; i < HEADERS.size(); i++) {
        header.createCell(i).setCellValue(HEADERS.get(i));
      }

      for (int r = 0; r < rows.size(); r++) {
        Row row = sheet.createRow(r + 1);
        List<Object> cells = rows.get(r);
        for (int c = 0; c < cells.size(); c++) {
          Object value = cells.get(c);
          if (value == null) {
            continue;
          }
          Cell cell = row.createCell(c);
          if (value instanceof java.time.LocalDate date) {
            // A real Excel date cell, not text: exercises the date-formatted path.
            cell.setCellValue(date);
            cell.setCellStyle(dateStyle);
          } else if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
          } else {
            cell.setCellValue(String.valueOf(value));
          }
        }
      }

      workbook.write(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
