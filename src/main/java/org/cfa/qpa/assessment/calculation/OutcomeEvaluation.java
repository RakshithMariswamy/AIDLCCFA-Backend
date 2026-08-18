package org.cfa.qpa.assessment.calculation;

import java.math.BigDecimal;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;

/**
 * The applicant-level measures and the outcome they produce.
 *
 * <p>Shortfalls are persisted alongside the outcome so a result can be explained
 * numerically without recalculating it — an assessor reading a stored decision back
 * to an applicant needs "480 hours short", not just "short of hours".
 *
 * @param outcome the decided outcome after precedence is applied
 * @param qualifyingHours total qualifying hours across all records
 * @param practiceSpanMonths whole months of merged practice
 * @param directQualifyingHours qualifying hours from direct decision-making work
 * @param directQualifyingHoursProportion {@code directQualifyingHours /
 *     qualifyingHours}, or {@code null} when there are no qualifying hours to divide
 * @param hoursShortfall hours below the requirement; zero when met
 * @param monthsShortfall months below the requirement; zero when met
 * @param directProportionShortfall proportion below the requirement; zero when met
 */
public record OutcomeEvaluation(
    AssessmentOutcome outcome,
    BigDecimal qualifyingHours,
    int practiceSpanMonths,
    BigDecimal directQualifyingHours,
    BigDecimal directQualifyingHoursProportion,
    BigDecimal hoursShortfall,
    int monthsShortfall,
    BigDecimal directProportionShortfall) {}
