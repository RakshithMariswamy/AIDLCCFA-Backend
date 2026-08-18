package org.cfa.qpa.bulk;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Story 7c4adb17 — workbook dates, numbers, and text normalised or flagged. */
class CellValueNormalizerTest {

  private final CellValueNormalizer normalizer = new CellValueNormalizer();

  @ParameterizedTest(name = "reads \"{0}\" as {1}")
  @CsvSource({
    "2021-03-15,      2021-03-15",
    "15/03/2021,      2021-03-15",
    "15-03-2021,      2021-03-15",
    "15-Mar-2021,     2021-03-15",
    "15 Mar 2021,     2021-03-15",
    "15-March-2021,   2021-03-15",
    "2021/03/15,      2021-03-15",
    // Excel five-digit serial for 15 March 2021.
    "44270,           2021-03-15"
  })
  @DisplayName("AC-1: every supported date representation converts to one calendar date")
  void parsesSupportedDateFormats(String raw, LocalDate expected) {
    CellValueNormalizer.Parsed<LocalDate> parsed = normalizer.date(raw);

    assertThat(parsed.isPresent()).isTrue();
    assertThat(parsed.value()).isEqualTo(expected);
  }

  @Test
  @DisplayName("a month above 12 in the second position fixes a day-first reading")
  void resolvesDayFirstWhenSecondComponentCannotBeAMonth() {
    // 25 cannot be a month, so 03/25/2021 must be month-first.
    assertThat(normalizer.date("03/25/2021").value()).isEqualTo(LocalDate.of(2021, 3, 25));
    // 25 cannot be a month, so 25/03/2021 must be day-first.
    assertThat(normalizer.date("25/03/2021").value()).isEqualTo(LocalDate.of(2021, 3, 25));
  }

  @ParameterizedTest(name = "flags \"{0}\" as ambiguous")
  @ValueSource(strings = {"03/04/2021", "01/02/2020", "12/11/2019", "05-06-2021"})
  @DisplayName("AC-3: a date readable two ways is ambiguous, never guessed")
  void flagsAmbiguousDates(String raw) {
    CellValueNormalizer.Parsed<LocalDate> parsed = normalizer.date(raw);

    assertThat(parsed.status()).isEqualTo(CellValueNormalizer.Status.AMBIGUOUS);
    assertThat(parsed.value()).isNull();
  }

  @ParameterizedTest(name = "cannot read \"{0}\"")
  @ValueSource(strings = {"not a date", "31/02/2021", "2021-13-01", "15/03/21", "Q1 2021", "--"})
  @DisplayName("AC-3: unreadable dates are reported, not silently dropped")
  void reportsUnparseableDates(String raw) {
    assertThat(normalizer.date(raw).status())
        .isEqualTo(CellValueNormalizer.Status.UNPARSEABLE);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "\t"})
  @DisplayName("a blank date cell is absent, which for End Date means ongoing")
  void treatsBlankDateAsAbsent(String raw) {
    assertThat(normalizer.date(raw).status()).isEqualTo(CellValueNormalizer.Status.ABSENT);
  }

  @ParameterizedTest(name = "reads \"{0}\" as {1}")
  @CsvSource({
    "40,            40",
    "37.5,          37.5",
    "' 37.5 ',      37.5",
    "'1,200.75',    1200.75",
    "0.75,          0.75",
    "75%,           0.75",
    "100%,          1",
    "0,             0"
  })
  @DisplayName("numbers written as text, with separators, or as percentages all convert")
  void parsesDecimals(String raw, String expected) {
    assertThat(normalizer.decimal(raw).value()).isEqualByComparingTo(expected);
  }

  @ParameterizedTest(name = "cannot read \"{0}\"")
  @ValueSource(strings = {"forty", "n/a", "TBC", "40 hours", "-", "%"})
  @DisplayName("AC-3: Hours Per Week text that is not a number is reported")
  void reportsUnparseableDecimals(String raw) {
    assertThat(normalizer.decimal(raw).status())
        .isEqualTo(CellValueNormalizer.Status.UNPARSEABLE);
  }

  @Test
  @DisplayName("AC-2: surrounding and repeated whitespace is normalised")
  void normalisesWhitespace() {
    assertThat(normalizer.text("  Investment   support  ")).contains("Investment support");
    assertThat(normalizer.text("Full-time")).contains("Full-time");
    assertThat(normalizer.text("   ")).isEmpty();
    assertThat(normalizer.text(null)).isEmpty();
  }

  @Test
  @DisplayName("a non-breaking space is treated as blank, as spreadsheet exports produce it")
  void treatsNonBreakingSpaceAsBlank() {
    assertThat(normalizer.text(" ")).isEmpty();
    assertThat(normalizer.date(" ").status()).isEqualTo(CellValueNormalizer.Status.ABSENT);
  }

  @Test
  @DisplayName("an Excel serial from a formatted date cell converts to the same date")
  void convertsExcelSerialNumbers() {
    assertThat(normalizer.fromExcelSerial(44270)).isEqualTo(LocalDate.of(2021, 3, 15));
    assertThat(normalizer.fromExcelSerial(45000)).isEqualTo(LocalDate.of(2023, 3, 15));
  }

  @Test
  @DisplayName("a negative number is read, so the range rule can reject it explicitly")
  void parsesNegativeNumbersForLaterValidation() {
    // Normalisation reports what was written; plausibility is a validation decision.
    assertThat(normalizer.decimal("-5").value()).isEqualByComparingTo("-5");
  }
}
