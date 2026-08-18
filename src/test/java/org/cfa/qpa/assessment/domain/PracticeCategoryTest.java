package org.cfa.qpa.assessment.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** The four approved categories, their fixed weights, and tolerant resolution. */
class PracticeCategoryTest {

  @Test
  @DisplayName("exactly four categories exist with the approved weights")
  void hasExactlyFourApprovedWeights() {
    assertThat(PracticeCategory.values()).hasSize(4);
    assertThat(PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING.weight())
        .isEqualByComparingTo("1.00");
    assertThat(PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS.weight())
        .isEqualByComparingTo("0.60");
    assertThat(PracticeCategory.ACADEMIC_TEACHING_AND_RESEARCH.weight())
        .isEqualByComparingTo("0.40");
    assertThat(PracticeCategory.UNRELATED_ACTIVITY.weight()).isEqualByComparingTo("0.00");
  }

  @Test
  @DisplayName("only direct investment decision-making counts towards the relevance threshold")
  void identifiesTheDirectCategory() {
    assertThat(PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING.isDirectDecisionMaking())
        .isTrue();
    assertThat(PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS.isDirectDecisionMaking())
        .isFalse();
    assertThat(PracticeCategory.ACADEMIC_TEACHING_AND_RESEARCH.isDirectDecisionMaking()).isFalse();
    assertThat(PracticeCategory.UNRELATED_ACTIVITY.isDirectDecisionMaking()).isFalse();
  }

  @ParameterizedTest(name = "resolves \"{0}\"")
  @ValueSource(
      strings = {
        "INVESTMENT_SUPPORT_AND_ANALYSIS",
        "Investment support and analysis",
        "  investment support and analysis  ",
        "Investment Support And Analysis",
        "Investment support & analysis",
        "investment-support-and-analysis",
        "Investment support & analysis   "
      })
  @DisplayName("normalises the known workbook spelling variations")
  void resolvesKnownVariations(String submitted) {
    assertThat(PracticeCategory.resolve(submitted))
        .contains(PracticeCategory.INVESTMENT_SUPPORT_AND_ANALYSIS);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "Something else", "Investment", "DIRECT", "Unrelated activities"})
  @DisplayName("does not guess at an unrecognised category")
  void returnsEmptyForUnrecognisedValues(String submitted) {
    assertThat(PracticeCategory.resolve(submitted)).isEmpty();
  }

  @Test
  @DisplayName("every category has a human-readable label")
  void exposesLabels() {
    assertThat(PracticeCategory.DIRECT_INVESTMENT_DECISION_MAKING.label())
        .isEqualTo("Direct investment decision-making");
    assertThat(PracticeCategory.UNRELATED_ACTIVITY.label()).isEqualTo("Unrelated activity");
  }
}
