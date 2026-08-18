package org.cfa.qpa.assessment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.cfa.qpa.assessment.dto.AssessmentDtos;
import org.cfa.qpa.auth.CurrentUser;
import org.cfa.qpa.auth.JwtService;
import org.cfa.qpa.auth.Role;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Single-case assessment, assessment lookup, and user-scoped history. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Assessments", description = "Single-case assessment and assessment history")
public class AssessmentController {

  private final AssessmentService assessmentService;

  public AssessmentController(AssessmentService assessmentService) {
    this.assessmentService = assessmentService;
  }

  @PostMapping("/assessments/single")
  @PreAuthorize("hasAuthority('" + Role.ASSESSMENT_CREATE + "')")
  @Operation(
      summary = "Assess one applicant immediately",
      description =
          "Calculates and persists an applicant-level assessment using the same engine as "
              + "bulk workbook processing, so identical data yields an identical result.")
  @ApiResponse(responseCode = "201", description = "Assessment calculated and persisted")
  @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
  @ApiResponse(responseCode = "422", description = "Request failed structural validation")
  public ResponseEntity<AssessmentDtos.AssessmentResponse> assessSingle(
      @Valid @RequestBody AssessmentDtos.SingleAssessmentRequest request,
      @CurrentUser JwtService.AuthenticatedUser user) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(assessmentService.assessSingle(request, user.userId()));
  }

  /**
   * Lists the signed-in user's assessments.
   *
   * <p>Mapped at both paths because the approved API contract names {@code /assessments}
   * while the history story names {@code /me/assessments}; both are the same
   * user-scoped list, so they share one implementation rather than diverging.
   */
  @GetMapping({"/assessments", "/me/assessments"})
  @PreAuthorize("hasAuthority('" + Role.ASSESSMENT_HISTORY_READ + "')")
  @Operation(
      summary = "List the signed-in user's assessments",
      description = "Results are always restricted to assessments created by the caller.")
  @ApiResponse(responseCode = "200", description = "A page of assessments")
  @ApiResponse(responseCode = "400", description = "Invalid page, size, filter or sort")
  public ResponseEntity<AssessmentDtos.PagedResponse<AssessmentDtos.AssessmentListItemDto>>
      listAssessments(
          @RequestParam(required = false) Integer page,
          @RequestParam(required = false) Integer size,
          @RequestParam(required = false) String sourceType,
          @RequestParam(required = false) String outcome,
          @RequestParam(required = false) String applicantRef,
          @RequestParam(required = false) String sort,
          @CurrentUser JwtService.AuthenticatedUser user) {
    return ResponseEntity.ok(
        assessmentService.listAssessments(
            user.userId(), page, size, sourceType, outcome, applicantRef, sort));
  }

  @GetMapping("/assessments/{assessmentId}")
  @PreAuthorize("hasAuthority('" + Role.ASSESSMENT_HISTORY_READ + "')")
  @Operation(
      summary = "Retrieve a stored assessment",
      description =
          "Returns the persisted snapshot and its reasons, not a recalculation, so a "
              + "decision reads back exactly as it was given.")
  @ApiResponse(responseCode = "200", description = "The stored assessment")
  @ApiResponse(responseCode = "404", description = "No such assessment for this user")
  public ResponseEntity<AssessmentDtos.AssessmentResponse> getAssessment(
      @PathVariable UUID assessmentId, @CurrentUser JwtService.AuthenticatedUser user) {
    return ResponseEntity.ok(assessmentService.getAssessment(assessmentId, user.userId()));
  }
}
