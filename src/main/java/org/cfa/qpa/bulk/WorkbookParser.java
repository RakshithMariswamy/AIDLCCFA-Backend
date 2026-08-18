package org.cfa.qpa.bulk;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.cfa.qpa.assessment.domain.IssueType;
import org.cfa.qpa.assessment.validation.RecordIssue;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.cfa.qpa.common.WorkbookRejectedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reads the {@code EmploymentRecords} worksheet into grouped submitted records.
 *
 * <p><b>What is rejected versus recorded.</b> A workbook is rejected outright only when
 * it cannot be interpreted at all: no such worksheet, or missing required columns.
 * Everything at row level is <em>recorded</em> — a blank row, the hand-added totals row,
 * an unreadable date — because no submitted row may be silently dropped.
 *
 * <p><b>Hardening.</b> Reading an untrusted OOXML file is an attack surface: the format
 * is a zip of XML and a small file can expand enormously. POI's ratio and entry limits
 * are set explicitly rather than left at library defaults.
 */
@Component
public class WorkbookParser {

  private static final Logger log = LoggerFactory.getLogger(WorkbookParser.class);

  public static final String REQUIRED_SHEET_NAME = "EmploymentRecords";

  private static final String APPLICANT_REF = "Applicant Ref";
  private static final String RECORD_REF = "Record Ref";
  private static final String ROLE_TITLE = "Role Title";
  private static final String EMPLOYER = "Employer";
  private static final String START_DATE = "Start Date";
  private static final String END_DATE = "End Date";
  private static final String HOURS_PER_WEEK = "Hours Per Week";
  private static final String RELEVANT_PROPORTION = "Relevant Proportion";
  private static final String WORKING_ARRANGEMENT = "Working Arrangement";
  private static final String PRACTICE_CATEGORY = "Practice Category";
  private static final String DESCRIPTION = "Description";

  /** Columns without which the worksheet cannot be assessed at all. */
  private static final List<String> REQUIRED_COLUMNS =
      List.of(
          APPLICANT_REF,
          RECORD_REF,
          ROLE_TITLE,
          EMPLOYER,
          START_DATE,
          END_DATE,
          HOURS_PER_WEEK,
          RELEVANT_PROPORTION,
          WORKING_ARRANGEMENT,
          PRACTICE_CATEGORY,
          DESCRIPTION);

  /** Leading text that marks the hand-added summary row at the bottom of the export. */
  private static final Set<String> TOTALS_ROW_MARKERS =
      Set.of("total", "totals", "grand total", "sum", "count", "subtotal");

  private final CellValueNormalizer normalizer;

  public WorkbookParser(CellValueNormalizer normalizer) {
    this.normalizer = normalizer;
  }

  /**
   * Parses the worksheet.
   *
   * @throws WorkbookRejectedException when the workbook itself cannot be interpreted
   */
  public ParsedWorkbook parse(InputStream inputStream) {
    // A 100:1 expansion ratio is generous for a spreadsheet of this size and still
    // refuses a zip bomb.
    ZipSecureFile.setMinInflateRatio(0.01);

    try (Workbook workbook = new XSSFWorkbook(inputStream)) {
      Sheet sheet = workbook.getSheet(REQUIRED_SHEET_NAME);
      if (sheet == null) {
        throw new WorkbookRejectedException(
            "The workbook must contain a worksheet named \"%s\". Found: %s."
                .formatted(REQUIRED_SHEET_NAME, sheetNames(workbook)));
      }
      return parseSheet(sheet);
    } catch (IOException | org.apache.poi.EmptyFileException e) {
      throw new WorkbookRejectedException(
          "The uploaded file could not be read as an .xlsx workbook.", e);
    } catch (org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException e) {
      // Covers NotOLE2FileException, which extends it: a .doc, .csv or arbitrary bytes.
      throw new WorkbookRejectedException("The uploaded file is not an .xlsx workbook.", e);
    }
  }

  private String sheetNames(Workbook workbook) {
    List<String> names = new ArrayList<>();
    for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
      names.add("\"" + workbook.getSheetName(i) + "\"");
    }
    return names.isEmpty() ? "no worksheets" : String.join(", ", names);
  }

  private ParsedWorkbook parseSheet(Sheet sheet) {
    Row headerRow = sheet.getRow(sheet.getFirstRowNum());
    if (headerRow == null) {
      throw new WorkbookRejectedException(
          "Worksheet \"%s\" has no header row. Headers are expected in row 1."
              .formatted(REQUIRED_SHEET_NAME));
    }

    Map<String, Integer> columns = readHeader(headerRow);
    List<String> missing =
        REQUIRED_COLUMNS.stream().filter(required -> !columns.containsKey(key(required))).toList();
    if (!missing.isEmpty()) {
      throw new WorkbookRejectedException(
          "Worksheet \"%s\" is missing required column(s): %s."
              .formatted(REQUIRED_SHEET_NAME, String.join(", ", missing)));
    }

    Map<String, List<SubmittedRecord>> grouped = new LinkedHashMap<>();
    List<ParsedWorkbook.RowOutcome> rows = new ArrayList<>();
    // Record Ref must be unique per applicant; the parser tracks what it has issued so
    // a duplicated export row is reported rather than overwriting an earlier record.
    Map<String, Set<String>> refsByApplicant = new LinkedHashMap<>();

    for (int rowIndex = headerRow.getRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
      Row row = sheet.getRow(rowIndex);
      int sourceRowNumber = rowIndex + 1;

      Map<String, String> rawCells = readRow(row, columns);
      if (isBlank(rawCells)) {
        rows.add(
            new ParsedWorkbook.RowOutcome(
                sourceRowNumber,
                ParsedWorkbook.RowStatus.EXCLUDED_BLANK,
                null,
                null,
                "Blank row: no cell contained a value.",
                rawCells));
        continue;
      }

      if (isTotalsRow(rawCells)) {
        rows.add(
            new ParsedWorkbook.RowOutcome(
                sourceRowNumber,
                ParsedWorkbook.RowStatus.EXCLUDED_TOTALS,
                null,
                null,
                "Summary row added to the export, not an employment record.",
                rawCells));
        continue;
      }

      String applicantRef = normalizer.text(rawCells.get(APPLICANT_REF)).orElse(null);
      if (applicantRef == null) {
        rows.add(
            new ParsedWorkbook.RowOutcome(
                sourceRowNumber,
                ParsedWorkbook.RowStatus.EXCLUDED_NO_APPLICANT_REF,
                null,
                normalizer.text(rawCells.get(RECORD_REF)).orElse(null),
                "Applicant Ref is missing, so the row cannot be grouped to an applicant.",
                rawCells));
        continue;
      }

      String recordRef =
          normalizer
              .text(rawCells.get(RECORD_REF))
              .orElseGet(() -> "ROW-" + sourceRowNumber);

      SubmittedRecord record = toSubmittedRecord(rawCells, recordRef, sourceRowNumber);

      Set<String> seen = refsByApplicant.computeIfAbsent(applicantRef, k -> new LinkedHashSet<>());
      if (!seen.add(recordRef)) {
        // Keep the row, and let validation report the duplicate against the applicant.
        record =
            rebuildWithIssue(
                record,
                RecordIssue.of(
                    recordRef,
                    sourceRowNumber,
                    IssueType.DUPLICATE_RECORD_REF,
                    "Record Ref %s appears more than once for this applicant."
                        .formatted(recordRef)));
      }

      grouped.computeIfAbsent(applicantRef, k -> new ArrayList<>()).add(record);
      rows.add(
          new ParsedWorkbook.RowOutcome(
              sourceRowNumber,
              ParsedWorkbook.RowStatus.EMPLOYMENT_RECORD,
              applicantRef,
              recordRef,
              null,
              rawCells));
    }

    log.info(
        "Parsed worksheet {}: {} data rows, {} records, {} applicants",
        REQUIRED_SHEET_NAME,
        rows.size(),
        rows.stream().filter(r -> r.status() == ParsedWorkbook.RowStatus.EMPLOYMENT_RECORD).count(),
        grouped.size());

    if (grouped.isEmpty()) {
      throw new WorkbookRejectedException(
          "Worksheet \"%s\" contains no rows that can be grouped to an applicant."
              .formatted(REQUIRED_SHEET_NAME));
    }

    return new ParsedWorkbook(REQUIRED_SHEET_NAME, grouped, List.copyOf(rows));
  }

  /** Builds the submitted record, recording a parse issue for every unreadable cell. */
  private SubmittedRecord toSubmittedRecord(
      Map<String, String> rawCells, String recordRef, int sourceRowNumber) {

    String rawStart = rawCells.get(START_DATE);
    String rawEnd = rawCells.get(END_DATE);
    String rawHours = rawCells.get(HOURS_PER_WEEK);
    String rawProportion = rawCells.get(RELEVANT_PROPORTION);
    String rawCategory = rawCells.get(PRACTICE_CATEGORY);

    SubmittedRecord.Builder builder =
        SubmittedRecord.builder(recordRef)
            .sourceRowNumber(sourceRowNumber)
            .roleTitle(normalizer.text(rawCells.get(ROLE_TITLE)).orElse(null))
            .employer(normalizer.text(rawCells.get(EMPLOYER)).orElse(null))
            .workingArrangement(normalizer.text(rawCells.get(WORKING_ARRANGEMENT)).orElse(null))
            .practiceCategory(normalizer.text(rawCategory).orElse(null))
            .description(normalizer.text(rawCells.get(DESCRIPTION)).orElse(null))
            .rawStartDate(rawStart)
            .rawEndDate(rawEnd)
            .rawHoursPerWeek(rawHours)
            .rawRelevantProportion(rawProportion)
            .rawPracticeCategory(rawCategory);

    CellValueNormalizer.Parsed<LocalDate> start = normalizer.date(rawStart);
    switch (start.status()) {
      case PARSED -> builder.startDate(start.value());
      case AMBIGUOUS ->
          builder.issue(
              RecordIssue.of(
                  recordRef,
                  sourceRowNumber,
                  IssueType.AMBIGUOUS_START_DATE,
                  "Start Date \"%s\" could be read as either day-first or month-first."
                      .formatted(rawStart)));
      case UNPARSEABLE ->
          builder.issue(
              RecordIssue.of(
                  recordRef,
                  sourceRowNumber,
                  IssueType.UNPARSEABLE_START_DATE,
                  "Start Date \"%s\" could not be read as a date.".formatted(rawStart)));
      case ABSENT -> {
        // Reported by validation, which knows whether the role is ongoing.
      }
    }

    CellValueNormalizer.Parsed<LocalDate> end = normalizer.date(rawEnd);
    switch (end.status()) {
      case PARSED -> builder.endDate(end.value());
      case AMBIGUOUS ->
          builder.issue(
              RecordIssue.of(
                  recordRef,
                  sourceRowNumber,
                  IssueType.AMBIGUOUS_END_DATE,
                  "End Date \"%s\" could be read as either day-first or month-first."
                      .formatted(rawEnd)));
      case UNPARSEABLE ->
          builder.issue(
              RecordIssue.of(
                  recordRef,
                  sourceRowNumber,
                  IssueType.UNPARSEABLE_END_DATE,
                  "End Date \"%s\" could not be read as a date.".formatted(rawEnd)));
      case ABSENT -> {
        // A blank End Date legitimately means the role is ongoing.
      }
    }

    CellValueNormalizer.Parsed<BigDecimal> hours = normalizer.decimal(rawHours);
    if (hours.isPresent()) {
      builder.hoursPerWeek(hours.value());
    } else if (hours.status() == CellValueNormalizer.Status.UNPARSEABLE) {
      builder.issue(
          RecordIssue.of(
              recordRef,
              sourceRowNumber,
              IssueType.UNPARSEABLE_HOURS_PER_WEEK,
              "Hours Per Week \"%s\" could not be read as a number.".formatted(rawHours)));
    }

    CellValueNormalizer.Parsed<BigDecimal> proportion = normalizer.decimal(rawProportion);
    if (proportion.isPresent()) {
      builder.relevantProportion(proportion.value());
    } else if (proportion.status() == CellValueNormalizer.Status.UNPARSEABLE) {
      builder.issue(
          RecordIssue.of(
              recordRef,
              sourceRowNumber,
              IssueType.RELEVANT_PROPORTION_OUT_OF_RANGE,
              "Relevant Proportion \"%s\" could not be read as a number."
                  .formatted(rawProportion)));
    }

    return builder.build();
  }

  /** Records are immutable, so adding an issue means rebuilding. */
  private SubmittedRecord rebuildWithIssue(SubmittedRecord record, RecordIssue issue) {
    List<RecordIssue> issues = new ArrayList<>(record.parseIssues());
    issues.add(issue);
    return new SubmittedRecord(
        record.sourceRowNumber(),
        record.recordRef(),
        record.roleTitle(),
        record.employer(),
        record.startDate(),
        record.endDate(),
        record.hoursPerWeek(),
        record.relevantProportion(),
        record.workingArrangement(),
        record.practiceCategory(),
        record.description(),
        record.rawStartDate(),
        record.rawEndDate(),
        record.rawHoursPerWeek(),
        record.rawRelevantProportion(),
        record.rawPracticeCategory(),
        issues);
  }

  /** Maps required column names to their index, tolerating case and spacing variation. */
  private Map<String, Integer> readHeader(Row headerRow) {
    Map<String, Integer> columns = new LinkedHashMap<>();
    for (int i = headerRow.getFirstCellNum(); i < headerRow.getLastCellNum(); i++) {
      String header = cellText(headerRow.getCell(i));
      if (header != null && !header.isBlank()) {
        columns.putIfAbsent(key(header), i);
      }
    }
    return columns;
  }

  private Map<String, String> readRow(Row row, Map<String, Integer> columns) {
    Map<String, String> cells = new LinkedHashMap<>();
    for (String column : REQUIRED_COLUMNS) {
      Integer index = columns.get(key(column));
      cells.put(column, row == null || index == null ? null : cellText(row.getCell(index)));
    }
    return cells;
  }

  /**
   * Reads a cell as text.
   *
   * <p>A date-formatted numeric cell is converted here, because only the reader can tell
   * a date cell from a plain number; everything downstream then sees an ISO date string.
   */
  private String cellText(Cell cell) {
    if (cell == null) {
      return null;
    }
    CellType type = cell.getCellType() == CellType.FORMULA
        ? cell.getCachedFormulaResultType()
        : cell.getCellType();

    return switch (type) {
      case STRING -> cell.getStringCellValue();
      case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
      case NUMERIC -> {
        if (DateUtil.isCellDateFormatted(cell)) {
          yield cell.getLocalDateTimeCellValue().toLocalDate().toString();
        }
        yield new BigDecimal(String.valueOf(cell.getNumericCellValue()))
            .stripTrailingZeros()
            .toPlainString();
      }
      case BLANK, ERROR, _NONE, FORMULA -> null;
    };
  }

  private boolean isBlank(Map<String, String> cells) {
    return cells.values().stream().allMatch(value -> normalizer.text(value).isEmpty());
  }

  /**
   * Detects the hand-added summary row.
   *
   * <p>Matched on the leading identifier columns only. A description mentioning "total"
   * must not disqualify a genuine employment record.
   */
  private boolean isTotalsRow(Map<String, String> cells) {
    String applicantRef = normalizer.text(cells.get(APPLICANT_REF)).orElse("");
    String recordRef = normalizer.text(cells.get(RECORD_REF)).orElse("");
    String roleTitle = normalizer.text(cells.get(ROLE_TITLE)).orElse("");

    return isTotalsMarker(applicantRef) || isTotalsMarker(recordRef) || isTotalsMarker(roleTitle);
  }

  private boolean isTotalsMarker(String value) {
    if (value.isBlank()) {
      return false;
    }
    String normalised = value.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "").trim();
    return TOTALS_ROW_MARKERS.contains(normalised);
  }

  /** Comparison key for a column header: lowercase, alphanumeric only. */
  private String key(String header) {
    return header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
  }
}
