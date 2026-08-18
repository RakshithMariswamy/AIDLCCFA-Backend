package org.cfa.qpa.bulk;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.cfa.qpa.auth.CurrentUser;
import org.cfa.qpa.auth.JwtService;
import org.cfa.qpa.auth.Role;
import org.cfa.qpa.bulk.dto.BulkDtos;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Bulk workbook upload, reconciliation, and the operational results file. */
@RestController
@RequestMapping("/api/v1/bulk-assessments")
@Tag(name = "Bulk assessment", description = "Workbook upload, reconciliation and results")
public class BulkAssessmentController {

  private final WorkbookImportService importService;
  private final ResultsFileService resultsFileService;

  public BulkAssessmentController(
      WorkbookImportService importService, ResultsFileService resultsFileService) {
    this.importService = importService;
    this.resultsFileService = resultsFileService;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAuthority('" + Role.BULK_ASSESSMENT_CREATE + "')")
  @Operation(
      summary = "Upload and assess the EmploymentRecords workbook",
      description =
          "Groups rows by Applicant Ref and produces one assessment per applicant using "
              + "the same engine as single-case assessment. Every submitted row is "
              + "accounted for in the run reconciliation.")
  @ApiResponse(responseCode = "201", description = "Workbook assessed and reconciled")
  @ApiResponse(responseCode = "400", description = "Missing or unreadable file")
  @ApiResponse(responseCode = "413", description = "Workbook exceeds the upload size limit")
  @ApiResponse(responseCode = "422", description = "Worksheet or required columns missing")
  public ResponseEntity<BulkDtos.BulkRunResponse> upload(
      @RequestPart("file") MultipartFile file,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate assessmentDate,
      @CurrentUser JwtService.AuthenticatedUser user) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(importService.importWorkbook(file, assessmentDate, user.userId()));
  }

  @GetMapping("/{bulkAssessmentRunId}")
  @PreAuthorize("hasAuthority('" + Role.ASSESSMENT_HISTORY_READ + "')")
  @Operation(summary = "Retrieve a completed bulk run and its applicant outcomes")
  @ApiResponse(responseCode = "200", description = "The run")
  @ApiResponse(responseCode = "404", description = "No such run for this user")
  public ResponseEntity<BulkDtos.BulkRunResponse> getRun(
      @PathVariable UUID bulkAssessmentRunId, @CurrentUser JwtService.AuthenticatedUser user) {
    return ResponseEntity.ok(importService.getRun(bulkAssessmentRunId, user.userId()));
  }

  /** Same payload as the run summary; named separately because Operations ask for it by name. */
  @GetMapping({"/{bulkAssessmentRunId}/summary", "/{bulkAssessmentRunId}/reconciliation"})
  @PreAuthorize("hasAuthority('" + Role.ASSESSMENT_HISTORY_READ + "')")
  @Operation(
      summary = "Retrieve the AC-14 reconciliation counts",
      description =
          "Records received, applicants assessed, applicants that could not be assessed, "
              + "and a count for each of the six outcomes.")
  public ResponseEntity<BulkDtos.ReconciliationDto> getReconciliation(
      @PathVariable UUID bulkAssessmentRunId, @CurrentUser JwtService.AuthenticatedUser user) {
    return ResponseEntity.ok(
        importService.getReconciliation(bulkAssessmentRunId, user.userId()));
  }

  @GetMapping("/{bulkAssessmentRunId}/issues")
  @PreAuthorize("hasAuthority('" + Role.ASSESSMENT_HISTORY_READ + "')")
  @Operation(summary = "List every recorded data-quality issue in a run")
  public ResponseEntity<List<BulkDtos.RunIssueDto>> getIssues(
      @PathVariable UUID bulkAssessmentRunId, @CurrentUser JwtService.AuthenticatedUser user) {
    return ResponseEntity.ok(importService.getIssues(bulkAssessmentRunId, user.userId()));
  }

  @GetMapping(value = "/{bulkAssessmentRunId}/results-file", produces = "text/csv")
  @PreAuthorize("hasAuthority('" + Role.ASSESSMENT_HISTORY_READ + "')")
  @Operation(
      summary = "Download the one-row-per-applicant results file",
      description =
          "Generated from the persisted snapshot, so repeated downloads of the same run "
              + "are identical.")
  public ResponseEntity<byte[]> downloadResultsFile(
      @PathVariable UUID bulkAssessmentRunId, @CurrentUser JwtService.AuthenticatedUser user) {

    ResultsFileService.ResultsFile file =
        resultsFileService.generate(bulkAssessmentRunId, user.userId());

    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(file.fileName()).build().toString())
        .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
        .body(file.csv().getBytes(StandardCharsets.UTF_8));
  }
}
