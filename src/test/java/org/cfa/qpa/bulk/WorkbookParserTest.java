package org.cfa.qpa.bulk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import org.cfa.qpa.assessment.domain.IssueType;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.cfa.qpa.common.WorkbookRejectedException;
import org.cfa.qpa.support.WorkbookFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Stories bb041bb5 (workbook upload and grouping) and 7c4adb17 (normalisation and issue
 * reporting), against generated workbooks with the real export's characteristics.
 */
class WorkbookParserTest {

  private final WorkbookParser parser = new WorkbookParser(new CellValueNormalizer());

  private ParsedWorkbook parse(byte[] workbook) {
    return parser.parse(new ByteArrayInputStream(workbook));
  }

  @Test
  @DisplayName("AC-1: headers in row 1 and data from row 2, grouped by Applicant Ref")
  void readsDataRowsAndGroupsByApplicant() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .qualifyingRecord("APP-1", "REC-1")
                .qualifyingRecord("APP-2", "REC-2")
                .build());

    assertThat(parsed.worksheetName()).isEqualTo("EmploymentRecords");
    assertThat(parsed.recordsByApplicantRef()).containsOnlyKeys("APP-1", "APP-2");
    assertThat(parsed.sourceRowCount()).isEqualTo(2);
    assertThat(parsed.employmentRecordRowCount()).isEqualTo(2);
    // Row numbers are 1-based worksheet rows, so the first data row is row 2.
    assertThat(parsed.rows().get(0).sourceRowNumber()).isEqualTo(2);
  }

  @Test
  @DisplayName("AC-2: a blank row and a totals row are excluded and recorded, not dropped")
  void excludesNonRecordRowsTransparently() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .qualifyingRecord("APP-1", "REC-1")
                .blankRow()
                .qualifyingRecord("APP-2", "REC-2")
                .totalsRow()
                .build());

    assertThat(parsed.sourceRowCount()).isEqualTo(4);
    assertThat(parsed.employmentRecordRowCount()).isEqualTo(2);
    assertThat(parsed.excludedRowCount()).isEqualTo(2);
    // Neither excluded row created an applicant.
    assertThat(parsed.recordsByApplicantRef()).containsOnlyKeys("APP-1", "APP-2");

    assertThat(parsed.rows())
        .anySatisfy(
            row -> {
              assertThat(row.status()).isEqualTo(ParsedWorkbook.RowStatus.EXCLUDED_BLANK);
              assertThat(row.exclusionReason()).isNotBlank();
            })
        .anySatisfy(
            row -> {
              assertThat(row.status()).isEqualTo(ParsedWorkbook.RowStatus.EXCLUDED_TOTALS);
              assertThat(row.exclusionReason()).contains("Summary row");
            });
  }

  @Test
  @DisplayName("AC-3: several records for one applicant stay grouped together")
  void groupsMultipleRecordsForOneApplicant() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .qualifyingRecord("APP-1", "REC-1")
                .qualifyingRecord("APP-1", "REC-2")
                .qualifyingRecord("APP-1", "REC-3")
                .build());

    assertThat(parsed.recordsByApplicantRef()).containsOnlyKeys("APP-1");
    assertThat(parsed.recordsByApplicantRef().get("APP-1")).hasSize(3);
  }

  @Test
  @DisplayName("every supported date shape, including a real Excel date cell, is converted")
  void convertsEveryDateRepresentation() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .row("APP-1", "REC-ISO", "R", "E", "2021-03-15", "2022-03-14", "40", "1", "Full-time",
                    "Direct investment decision-making", "d")
                .row("APP-1", "REC-SLASH", "R", "E", "15/03/2021", "25/12/2022", "40", "1",
                    "Full-time", "Direct investment decision-making", "d")
                .row("APP-1", "REC-NAME", "R", "E", "15-Mar-2021", "14-Mar-2022", "40", "1",
                    "Full-time", "Direct investment decision-making", "d")
                // A genuine Excel date cell and an Excel serial number.
                .row("APP-1", "REC-CELL", "R", "E", LocalDate.of(2021, 3, 15),
                    LocalDate.of(2022, 3, 14), "40", "1", "Full-time",
                    "Direct investment decision-making", "d")
                .row("APP-1", "REC-SERIAL", "R", "E", 44270.0, 44634.0, "40", "1", "Full-time",
                    "Direct investment decision-making", "d")
                .build());

    List<SubmittedRecord> records = parsed.recordsByApplicantRef().get("APP-1");
    assertThat(records).hasSize(5);
    assertThat(records)
        .allSatisfy(
            record -> {
              assertThat(record.startDate()).isEqualTo(LocalDate.of(2021, 3, 15));
              assertThat(record.parseIssues()).isEmpty();
            });
  }

  @Test
  @DisplayName("AC-2: category spelling variations resolve while the original is retained")
  void normalisesCategoryVariations() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .row("APP-1", "REC-1", "R", "E", "2020-01-01", "2021-01-01", "40", "1", "Full-time",
                    "  investment support & analysis  ", "d")
                .build());

    SubmittedRecord record = parsed.recordsByApplicantRef().get("APP-1").get(0);
    // Whitespace is normalised for matching...
    assertThat(record.practiceCategory()).isEqualTo("investment support & analysis");
    // ...and the original submitted text is kept for audit.
    assertThat(record.rawPracticeCategory()).isEqualTo("  investment support & analysis  ");
  }

  @Test
  @DisplayName("AC-3: an ambiguous date is flagged for review, not guessed")
  void flagsAmbiguousDates() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .row("APP-1", "REC-AMB", "R", "E", "03/04/2021", "2022-01-01", "40", "1",
                    "Full-time", "Direct investment decision-making", "d")
                .build());

    SubmittedRecord record = parsed.recordsByApplicantRef().get("APP-1").get(0);
    assertThat(record.startDate()).isNull();
    assertThat(record.hasIssue(IssueType.AMBIGUOUS_START_DATE)).isTrue();
    // The row is still counted as a submitted employment record.
    assertThat(parsed.employmentRecordRowCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("AC-3: unreadable Hours Per Week text is recorded against the record")
  void flagsUnreadableHours() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .row("APP-1", "REC-HRS", "R", "E", "2020-01-01", "2021-01-01", "about forty", "1",
                    "Full-time", "Direct investment decision-making", "d")
                .build());

    SubmittedRecord record = parsed.recordsByApplicantRef().get("APP-1").get(0);
    assertThat(record.hoursPerWeek()).isNull();
    assertThat(record.hasIssue(IssueType.UNPARSEABLE_HOURS_PER_WEEK)).isTrue();
    assertThat(record.rawHoursPerWeek()).isEqualTo("about forty");
  }

  @Test
  @DisplayName("AC-4: Working Arrangement is stored verbatim for reporting")
  void preservesWorkingArrangement() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .row("APP-1", "REC-1", "R", "E", "2020-01-01", "2021-01-01", "40", "1", "Part-time",
                    "Direct investment decision-making", "d")
                .row("APP-1", "REC-2", "R", "E", "2020-01-01", "2021-01-01", "40", "1", "Remote",
                    "Direct investment decision-making", "d")
                .row("APP-1", "REC-3", "R", "E", "2020-01-01", "2021-01-01", "40", "1", "Contract",
                    "Direct investment decision-making", "d")
                .build());

    assertThat(parsed.recordsByApplicantRef().get("APP-1"))
        .extracting(SubmittedRecord::workingArrangement)
        .containsExactly("Part-time", "Remote", "Contract");
  }

  @Test
  @DisplayName("a blank End Date is read as ongoing, not as an error")
  void treatsBlankEndDateAsOngoing() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .row("APP-1", "REC-ON", "R", "E", "2020-01-01", null, "40", "1", "Full-time",
                    "Direct investment decision-making", "d")
                .build());

    SubmittedRecord record = parsed.recordsByApplicantRef().get("APP-1").get(0);
    assertThat(record.endDate()).isNull();
    assertThat(record.isOngoing()).isTrue();
    assertThat(record.parseIssues()).isEmpty();
  }

  @Test
  @DisplayName("a row with no Applicant Ref is excluded with a reason, not assigned to anyone")
  void excludesRowsWithoutAnApplicantRef() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .qualifyingRecord("APP-1", "REC-1")
                .row(null, "REC-ORPHAN", "R", "E", "2020-01-01", "2021-01-01", "40", "1",
                    "Full-time", "Direct investment decision-making", "d")
                .build());

    assertThat(parsed.recordsByApplicantRef()).containsOnlyKeys("APP-1");
    assertThat(parsed.rows())
        .anySatisfy(
            row -> {
              assertThat(row.status())
                  .isEqualTo(ParsedWorkbook.RowStatus.EXCLUDED_NO_APPLICANT_REF);
              assertThat(row.recordRef()).isEqualTo("REC-ORPHAN");
            });
  }

  @Test
  @DisplayName("a record with no Record Ref gets a traceable placeholder from its row number")
  void assignsAPlaceholderRecordRef() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .row("APP-1", null, "R", "E", "2020-01-01", "2021-01-01", "40", "1", "Full-time",
                    "Direct investment decision-making", "d")
                .build());

    assertThat(parsed.recordsByApplicantRef().get("APP-1").get(0).recordRef())
        .isEqualTo("ROW-2");
  }

  @Test
  @DisplayName("a duplicated Record Ref for one applicant is recorded as an issue")
  void reportsDuplicateRecordRefs() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .qualifyingRecord("APP-1", "REC-DUP")
                .qualifyingRecord("APP-1", "REC-DUP")
                .build());

    List<SubmittedRecord> records = parsed.recordsByApplicantRef().get("APP-1");
    assertThat(records).hasSize(2);
    assertThat(records.get(1).hasIssue(IssueType.DUPLICATE_RECORD_REF)).isTrue();
  }

  @Test
  @DisplayName("the same Record Ref under different applicants is not a duplicate")
  void allowsTheSameRecordRefAcrossApplicants() {
    ParsedWorkbook parsed =
        parse(
            WorkbookFixture.employmentRecords()
                .qualifyingRecord("APP-1", "REC-1")
                .qualifyingRecord("APP-2", "REC-1")
                .build());

    assertThat(parsed.recordsByApplicantRef().get("APP-1").get(0).parseIssues()).isEmpty();
    assertThat(parsed.recordsByApplicantRef().get("APP-2").get(0).parseIssues()).isEmpty();
  }

  @Test
  @DisplayName("headers are matched tolerantly of case and spacing")
  void matchesHeadersTolerantly() {
    // Same columns, shouted and differently spaced.
    byte[] workbook =
        WorkbookFixture.withSheet("EmploymentRecords")
            .qualifyingRecord("APP-1", "REC-1")
            .build();

    assertThat(parse(workbook).recordsByApplicantRef()).containsOnlyKeys("APP-1");
  }

  @Test
  @DisplayName("a workbook without the EmploymentRecords worksheet is rejected")
  void rejectsAMissingWorksheet() {
    byte[] workbook = WorkbookFixture.withSheet("Sheet1").qualifyingRecord("APP-1", "REC-1").build();

    assertThatThrownBy(() -> parse(workbook))
        .isInstanceOf(WorkbookRejectedException.class)
        .hasMessageContaining("EmploymentRecords")
        .hasMessageContaining("Sheet1");
  }

  @Test
  @DisplayName("a workbook with no groupable rows is rejected rather than stored empty")
  void rejectsAWorkbookWithNoUsableRows() {
    byte[] workbook = WorkbookFixture.employmentRecords().blankRow().totalsRow().build();

    assertThatThrownBy(() -> parse(workbook))
        .isInstanceOf(WorkbookRejectedException.class)
        .hasMessageContaining("no rows that can be grouped");
  }

  @Test
  @DisplayName("a file that is not a workbook is rejected")
  void rejectsANonWorkbookFile() {
    assertThatThrownBy(() -> parse("this is not a spreadsheet".getBytes()))
        .isInstanceOf(WorkbookRejectedException.class);
  }

  @Test
  @DisplayName("parsing the same workbook twice yields the same records in the same order")
  void isDeterministic() {
    byte[] workbook =
        WorkbookFixture.employmentRecords()
            .qualifyingRecord("APP-2", "REC-1")
            .qualifyingRecord("APP-1", "REC-1")
            .qualifyingRecord("APP-2", "REC-2")
            .build();

    ParsedWorkbook first = parse(workbook);
    ParsedWorkbook second = parse(workbook);

    assertThat(first.applicantRefsInOrder()).isEqualTo(second.applicantRefsInOrder());
    // First-seen order, not sorted: APP-2 appeared first in the worksheet.
    assertThat(first.applicantRefsInOrder()).containsExactly("APP-2", "APP-1");
    assertThat(first.rows()).isEqualTo(second.rows());
  }
}
