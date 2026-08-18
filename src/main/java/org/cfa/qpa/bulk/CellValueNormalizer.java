package org.cfa.qpa.bulk;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Converts the inconsistent text in the weekly export into typed values.
 *
 * <p>The workbook is a hand-maintained export, so the same column arrives in several
 * shapes. Every supported shape is converted; anything else is reported rather than
 * guessed, and the original text is always kept by the caller for audit.
 *
 * <p><b>Ambiguous dates are never guessed.</b> {@code 03/04/2021} is 3 April under
 * day-first reading and 4 March under month-first. Both are plausible for a UK
 * organisation receiving international data, and choosing one silently would change
 * assessment results with no audit trail. Such values are reported as ambiguous and
 * route the applicant to manual review.
 */
@Component
public class CellValueNormalizer {

  /** Unambiguous textual date formats, tried in order. */
  private static final List<DateTimeFormatter> UNAMBIGUOUS_FORMATS =
      List.of(
          DateTimeFormatter.ISO_LOCAL_DATE,
          DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH),
          DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
          DateTimeFormatter.ofPattern("d-MMMM-yyyy", Locale.ENGLISH),
          DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH),
          DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.ENGLISH));

  /** Slash- or dash-separated numeric dates: the only shape that can be ambiguous. */
  private static final Pattern NUMERIC_DATE =
      Pattern.compile("^(\\d{1,4})[/\\-.](\\d{1,2})[/\\-.](\\d{1,4})$");

  /** The Excel 1900 date system's epoch, offset for its non-existent 29 Feb 1900. */
  private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);

  private static final int EXCEL_SERIAL_MIN = 1;
  private static final int EXCEL_SERIAL_MAX = 100_000;

  /**
   * The result of reading one cell.
   *
   * @param value the converted value, or null when it could not be converted
   * @param status why, when {@code value} is null
   */
  public record Parsed<T>(T value, Status status) {

    public static <T> Parsed<T> ok(T value) {
      return new Parsed<>(value, Status.PARSED);
    }

    public static <T> Parsed<T> absent() {
      return new Parsed<>(null, Status.ABSENT);
    }

    public static <T> Parsed<T> unparseable() {
      return new Parsed<>(null, Status.UNPARSEABLE);
    }

    public static <T> Parsed<T> ambiguous() {
      return new Parsed<>(null, Status.AMBIGUOUS);
    }

    public boolean isPresent() {
      return status == Status.PARSED;
    }
  }

  /** Outcome of reading a cell. */
  public enum Status {
    PARSED,
    /** The cell was blank. For End Date this legitimately means "ongoing". */
    ABSENT,
    /** The cell had content that is not a value of the expected type. */
    UNPARSEABLE,
    /** The cell could be read two different ways; a human must choose. */
    AMBIGUOUS
  }

  /**
   * Reads a date written as ISO, day-month-name, an Excel serial number, or a numeric
   * form.
   *
   * <p>Excel date cells are converted by the caller before reaching here, because only
   * the reader knows a cell's format; a bare number arriving here is treated as a serial.
   */
  public Parsed<LocalDate> date(String raw) {
    String value = trimToNull(raw);
    if (value == null) {
      return Parsed.absent();
    }

    for (DateTimeFormatter formatter : UNAMBIGUOUS_FORMATS) {
      try {
        return Parsed.ok(LocalDate.parse(value, formatter));
      } catch (DateTimeParseException ignored) {
        // Try the next supported shape.
      }
    }

    Parsed<LocalDate> serial = excelSerialDate(value);
    if (serial.status() != Status.UNPARSEABLE) {
      return serial;
    }

    return numericDate(value);
  }

  /**
   * Resolves a slash- or dash-separated numeric date.
   *
   * <p>Four-digit-first is unambiguous ISO order. Otherwise, a component above 12 in
   * either position fixes the reading; if both could be either, the value is ambiguous.
   */
  private Parsed<LocalDate> numericDate(String value) {
    Matcher matcher = NUMERIC_DATE.matcher(value);
    if (!matcher.matches()) {
      return Parsed.unparseable();
    }

    int first = Integer.parseInt(matcher.group(1));
    int second = Integer.parseInt(matcher.group(2));
    String thirdRaw = matcher.group(3);
    int third = Integer.parseInt(thirdRaw);

    // yyyy-m-d
    if (matcher.group(1).length() == 4) {
      return build(first, second, third);
    }
    // Two-digit years would themselves need a century guess, so they are not supported.
    if (thirdRaw.length() != 4) {
      return Parsed.unparseable();
    }

    boolean firstCanBeMonth = first >= 1 && first <= 12;
    boolean secondCanBeMonth = second >= 1 && second <= 12;

    if (secondCanBeMonth && !firstCanBeMonth) {
      return build(third, second, first); // d/m/yyyy
    }
    if (firstCanBeMonth && !secondCanBeMonth) {
      return build(third, first, second); // m/d/yyyy
    }
    if (!firstCanBeMonth && !secondCanBeMonth) {
      return Parsed.unparseable();
    }
    // Both readings are valid dates: refuse to choose.
    return Parsed.ambiguous();
  }

  private Parsed<LocalDate> build(int year, int month, int day) {
    try {
      return Parsed.ok(LocalDate.of(year, month, day));
    } catch (java.time.DateTimeException e) {
      return Parsed.unparseable();
    }
  }

  /** Reads a bare integer as an Excel 1900-system serial date. */
  private Parsed<LocalDate> excelSerialDate(String value) {
    if (!value.matches("^\\d{1,6}$")) {
      return Parsed.unparseable();
    }
    int serial = Integer.parseInt(value);
    if (serial < EXCEL_SERIAL_MIN || serial > EXCEL_SERIAL_MAX) {
      return Parsed.unparseable();
    }
    return Parsed.ok(EXCEL_EPOCH.plusDays(serial));
  }

  /** Converts an Excel serial number, used when the reader reports a numeric date cell. */
  public LocalDate fromExcelSerial(double serial) {
    return EXCEL_EPOCH.plusDays((long) serial);
  }

  /**
   * Reads a decimal written as a number or as text.
   *
   * <p>Thousands separators, surrounding whitespace, and a trailing percent sign are
   * tolerated; a percentage is converted to its fractional value so "75%" and "0.75"
   * mean the same thing in the Relevant Proportion column.
   */
  public Parsed<BigDecimal> decimal(String raw) {
    String value = trimToNull(raw);
    if (value == null) {
      return Parsed.absent();
    }

    boolean percent = value.endsWith("%");
    String cleaned = (percent ? value.substring(0, value.length() - 1) : value).trim();
    cleaned = cleaned.replace(",", "").replace(" ", "");

    if (cleaned.isEmpty()) {
      return Parsed.unparseable();
    }

    try {
      BigDecimal parsed = new BigDecimal(cleaned);
      if (percent) {
        parsed = parsed.divide(new BigDecimal("100"));
      }
      return Parsed.ok(parsed);
    } catch (NumberFormatException e) {
      return Parsed.unparseable();
    }
  }

  /**
   * Normalises a text cell for comparison while preserving what was written.
   *
   * <p>Only whitespace is normalised here; category matching applies its own tolerant
   * comparison, so this does not need to know about "&amp;" or capitalisation.
   */
  public Optional<String> text(String raw) {
    return Optional.ofNullable(trimToNull(raw)).map(value -> value.replaceAll("\\s+", " "));
  }

  private String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    // Non-breaking spaces are common in spreadsheet exports and are not trimmed by trim().
    String trimmed = value.replace(' ', ' ').trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
