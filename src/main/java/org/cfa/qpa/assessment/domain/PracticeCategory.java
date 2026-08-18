package org.cfa.qpa.assessment.domain;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

/**
 * The four approved practice categories and their fixed weightings.
 *
 * <p>The weights are a business rule fixed by the requirements baseline, not a
 * configuration value: exactly four categories exist and no other weight is
 * permitted. {@code UNRELATED_ACTIVITY} is deliberately retained with a zero
 * weight rather than filtered out, because a record must never disappear from an
 * assessment.
 */
public enum PracticeCategory {
  DIRECT_INVESTMENT_DECISION_MAKING(new BigDecimal("1.000")),
  INVESTMENT_SUPPORT_AND_ANALYSIS(new BigDecimal("0.600")),
  ACADEMIC_TEACHING_AND_RESEARCH(new BigDecimal("0.400")),
  UNRELATED_ACTIVITY(new BigDecimal("0.000"));

  private final BigDecimal weight;

  PracticeCategory(BigDecimal weight) {
    this.weight = weight;
  }

  public BigDecimal weight() {
    return weight;
  }

  /** True for the category that counts towards the direct-relevance threshold. */
  public boolean isDirectDecisionMaking() {
    return this == DIRECT_INVESTMENT_DECISION_MAKING;
  }

  /**
   * Resolves a submitted category value to an approved category.
   *
   * <p>Accepts the canonical enum name and the business labels used in the source
   * workbook. Matching is deliberately tolerant of case, surrounding whitespace,
   * separator characters, and "&amp;" written where the word "and" belongs, because
   * the weekly export is known to contain those variations. Anything that does not
   * resolve is returned as empty so the caller can flag the record rather than
   * guess a weight.
   */
  public static Optional<PracticeCategory> resolve(String submittedValue) {
    if (submittedValue == null || submittedValue.isBlank()) {
      return Optional.empty();
    }
    String normalised = normalise(submittedValue);
    for (PracticeCategory category : values()) {
      if (normalise(category.name()).equals(normalised)) {
        return Optional.of(category);
      }
    }
    return Optional.empty();
  }

  /**
   * Reduces a submitted value to a comparison key: lowercase, "&amp;" expanded to
   * "and", and every non-alphanumeric run collapsed away.
   */
  private static String normalise(String value) {
    return value
        .toLowerCase(Locale.ROOT)
        .replace("&", " and ")
        .replaceAll("[^a-z0-9]+", "");
  }

  /** The human-readable label used in reasons and exported results. */
  public String label() {
    return switch (this) {
      case DIRECT_INVESTMENT_DECISION_MAKING -> "Direct investment decision-making";
      case INVESTMENT_SUPPORT_AND_ANALYSIS -> "Investment support and analysis";
      case ACADEMIC_TEACHING_AND_RESEARCH -> "Academic teaching and research";
      case UNRELATED_ACTIVITY -> "Unrelated activity";
    };
  }
}
