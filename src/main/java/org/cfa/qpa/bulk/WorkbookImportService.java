package org.cfa.qpa.bulk;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.cfa.qpa.assessment.AssessmentMapper;
import org.cfa.qpa.assessment.AssessmentPersistenceService;
import org.cfa.qpa.assessment.calculation.ApplicantAssessment;
import org.cfa.qpa.assessment.calculation.AssessmentCalculationService;
import org.cfa.qpa.assessment.calculation.RecordContribution;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.domain.AssessmentPolicy;
import org.cfa.qpa.assessment.entity.Assessment;
import org.cfa.qpa.assessment.repo.AssessmentRepository;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.cfa.qpa.bulk.dto.BulkDtos;
import org.cfa.qpa.bulk.entity.BulkAssessmentRun;
import org.cfa.qpa.bulk.entity.BulkRunRow;
import org.cfa.qpa.bulk.repo.BulkAssessmentRunRepository;
import org.cfa.qpa.common.ResourceNotFoundException;
import org.cfa.qpa.common.WorkbookRejectedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Runs a whole workbook through the shared assessment engine.
 *
 * <p>One applicant produces exactly one assessment, however many rows they had. The
 * engine used here is the same {@link AssessmentCalculationService} the typed single-case
 * form uses, so the two workflows cannot give different answers for the same data.
 *
 * <p>The whole run is one transaction: a workbook is either fully assessed and
 * reconciled or not recorded at all, because a half-imported run would report counts
 * that do not reconcile.
 */
@Service
public class WorkbookImportService {

  private static final Logger log = LoggerFactory.getLogger(WorkbookImportService.class);

  private static final String XLSX_CONTENT_TYPE =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
  /** The first bytes of any zip container, which is what an .xlsx actually is. */
  private static final byte[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};

  private final WorkbookParser parser;
  private final AssessmentCalculationService calculationService;
  private final AssessmentPersistenceService persistenceService;
  private final AssessmentRepository assessmentRepository;
  private final BulkAssessmentRunRepository runRepository;
  private final AssessmentMapper mapper;
  private final Clock clock;

  public WorkbookImportService(
      WorkbookParser parser,
      AssessmentCalculationService calculationService,
      AssessmentPersistenceService persistenceService,
      AssessmentRepository assessmentRepository,
      BulkAssessmentRunRepository runRepository,
      AssessmentMapper mapper,
      Clock clock) {
    this.parser = parser;
    this.calculationService = calculationService;
    this.persistenceService = persistenceService;
    this.assessmentRepository = assessmentRepository;
    this.runRepository = runRepository;
    this.mapper = mapper;
    this.clock = clock;
  }

  /**
   * Parses, assesses, and persists a workbook.
   *
   * @param file the uploaded {@code .xlsx} workbook
   * @param requestedAssessmentDate the date ongoing roles are assessed to; defaults to
   *     today. Supplying it is what makes a rerun of the same file reproducible.
   * @param userId the submitting user
   */
  @Transactional
  public BulkDtos.BulkRunResponse importWorkbook(
      MultipartFile file, LocalDate requestedAssessmentDate, UUID userId) {

    byte[] content = readAndValidate(file);
    LocalDate assessmentDate =
        requestedAssessmentDate != null ? requestedAssessmentDate : LocalDate.now(clock);

    ParsedWorkbook parsed;
    try (InputStream stream = new java.io.ByteArrayInputStream(content)) {
      parsed = parser.parse(stream);
    } catch (IOException e) {
      throw new WorkbookRejectedException("The uploaded workbook could not be read.", e);
    }

    BulkAssessmentRun run =
        new BulkAssessmentRun(
            userId,
            originalFileName(file),
            parsed.worksheetName(),
            checksum(content),
            assessmentDate,
            AssessmentPolicy.CALCULATION_VERSION);

    for (ParsedWorkbook.RowOutcome row : parsed.rows()) {
      run.addRow(
          new BulkRunRow(
              row.sourceRowNumber(),
              row.status().name(),
              row.applicantRef(),
              row.recordRef(),
              row.exclusionReason(),
              row.rawCells()));
    }

    Map<AssessmentOutcome, Integer> outcomeCounts = new EnumMap<>(AssessmentOutcome.class);
    int assessed = 0;
    int unassessed = 0;
    List<Assessment> saved = new ArrayList<>();

    // Applicants are processed in first-seen order so a rerun writes identical rows.
    for (String applicantRef : parsed.applicantRefsInOrder()) {
      List<SubmittedRecord> records = parsed.recordsByApplicantRef().get(applicantRef);

      ApplicantAssessment assessment =
          calculationService.assess(applicantRef, records, assessmentDate);

      outcomeCounts.merge(assessment.outcome(), 1, Integer::sum);
      if (assessment.isUnassessed()) {
        unassessed++;
      } else {
        assessed++;
      }

      saved.add(
          persistenceService.toEntity(
              assessment,
              records,
              userId,
              AssessmentPersistenceService.SOURCE_BULK,
              run.getBulkAssessmentRunId()));
    }

    run.recordCounts(
        parsed.sourceRowCount(),
        (int) parsed.employmentRecordRowCount(),
        (int) parsed.excludedRowCount(),
        parsed.recordsByApplicantRef().size(),
        assessed,
        unassessed,
        outcomeCounts);

    // The run must exist before the assessments that reference it.
    runRepository.save(run);
    assessmentRepository.saveAll(saved);

    log.info(
        "Bulk run {} assessed {} applicants from {} rows ({} excluded)",
        run.getBulkAssessmentRunId(),
        parsed.recordsByApplicantRef().size(),
        parsed.sourceRowCount(),
        parsed.excludedRowCount());

    return toResponse(run, saved);
  }

  /** Loads a completed run the caller owns. */
  @Transactional(readOnly = true)
  public BulkDtos.BulkRunResponse getRun(UUID runId, UUID userId) {
    BulkAssessmentRun run = requireRun(runId, userId);
    return toResponse(run, assessmentRepository.findByBulkAssessmentRunIdOrderByApplicantRef(runId));
  }

  /** The reconciliation view for a run. */
  @Transactional(readOnly = true)
  public BulkDtos.ReconciliationDto getReconciliation(UUID runId, UUID userId) {
    return toReconciliation(requireRun(runId, userId));
  }

  /** Every recorded problem in a run, so an operator can work the exceptions. */
  @Transactional(readOnly = true)
  public List<BulkDtos.RunIssueDto> getIssues(UUID runId, UUID userId) {
    requireRun(runId, userId);

    List<BulkDtos.RunIssueDto> issues = new ArrayList<>();
    for (Assessment assessment :
        assessmentRepository.findByBulkAssessmentRunIdOrderByApplicantRef(runId)) {
      assessment.getEmploymentRecords().stream()
          .filter(record -> record.isUnassessable())
          .forEach(
              record ->
                  issues.add(
                      new BulkDtos.RunIssueDto(
                          assessment.getApplicantRef(),
                          record.getRecordRef(),
                          record.getSourceRowNumber(),
                          record.getUnassessableIssue())));
    }
    return issues;
  }

  BulkAssessmentRun requireRun(UUID runId, UUID userId) {
    return runRepository
        .findByBulkAssessmentRunIdAndCreatedByUserId(runId, userId)
        .orElseThrow(() -> new ResourceNotFoundException("Bulk run not found."));
  }

  private BulkDtos.BulkRunResponse toResponse(BulkAssessmentRun run, List<Assessment> assessments) {
    return new BulkDtos.BulkRunResponse(
        run.getBulkAssessmentRunId(),
        run.getSourceFileName(),
        run.getWorksheetName(),
        run.getSourceChecksum(),
        run.getAssessmentDate(),
        run.getCalculationVersion(),
        run.getSubmittedAt(),
        toReconciliation(run),
        assessments.stream().map(this::toApplicantSummary).toList());
  }

  private BulkDtos.ReconciliationDto toReconciliation(BulkAssessmentRun run) {
    List<BulkDtos.ExcludedRowDto> excluded =
        run.getRows().stream()
            .filter(row -> !ParsedWorkbook.RowStatus.EMPLOYMENT_RECORD.name().equals(row.getRowStatus()))
            .map(
                row ->
                    new BulkDtos.ExcludedRowDto(
                        row.getSourceRowNumber(), row.getRowStatus(), row.getExclusionReason()))
            .toList();

    return new BulkDtos.ReconciliationDto(
        run.getSourceRowCount(),
        run.getEmploymentRecordCount(),
        run.getExcludedRowCount(),
        run.getSourceRowCount() == run.getEmploymentRecordCount() + run.getExcludedRowCount(),
        run.getApplicantCount(),
        run.getApplicantsAssessedCount(),
        run.getApplicantsUnassessedCount(),
        run.getOutcomeCounts(),
        excluded);
  }

  private BulkDtos.ApplicantSummaryDto toApplicantSummary(Assessment assessment) {
    return new BulkDtos.ApplicantSummaryDto(
        assessment.getAssessmentId(),
        assessment.getApplicantRef(),
        assessment.getOutcome().name(),
        assessment.getOutcome().label(),
        assessment.getQualifyingHours(),
        assessment.getPracticeSpanMonths(),
        assessment.getDirectQualifyingHoursProportion(),
        assessment.getHoursShortfall(),
        assessment.getMonthsShortfall(),
        assessment.getRecordCount(),
        assessment.getUnassessableRecordCount(),
        assessment.getReasons().size(),
        assessment.getEmploymentRecords().stream()
            .anyMatch(record -> record.isConcurrencyCapped()));
  }

  /**
   * Reads the upload and checks it is an .xlsx before handing it to the parser.
   *
   * <p>The declared content type is client-supplied, so the file's own leading bytes are
   * checked too: an attacker-supplied name and MIME type must not decide what the parser
   * tries to open.
   */
  private byte[] readAndValidate(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new WorkbookRejectedException("A workbook file must be supplied.");
    }

    String name = originalFileName(file);
    if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx")) {
      throw new WorkbookRejectedException("The workbook must be an .xlsx file.");
    }

    String contentType = file.getContentType();
    if (contentType != null
        && !contentType.equals(XLSX_CONTENT_TYPE)
        && !contentType.equals("application/octet-stream")
        && !contentType.equals("application/zip")) {
      throw new WorkbookRejectedException(
          "Unsupported content type \"%s\". An .xlsx workbook is required."
              .formatted(contentType));
    }

    byte[] content;
    try {
      content = file.getBytes();
    } catch (IOException e) {
      throw new WorkbookRejectedException("The uploaded file could not be read.", e);
    }

    if (content.length < ZIP_MAGIC.length) {
      throw new WorkbookRejectedException("The uploaded file is empty or truncated.");
    }
    for (int i = 0; i < ZIP_MAGIC.length; i++) {
      if (content[i] != ZIP_MAGIC[i]) {
        throw new WorkbookRejectedException(
            "The uploaded file is not a valid .xlsx workbook.");
      }
    }
    return content;
  }

  private String originalFileName(MultipartFile file) {
    String name = file.getOriginalFilename();
    if (name == null || name.isBlank()) {
      return "upload.xlsx";
    }
    // Strip any path the client sent; only the file name is ever stored or logged.
    return java.nio.file.Paths.get(name).getFileName().toString();
  }

  /** SHA-256 of the uploaded bytes, so two runs of the same file are identifiable. */
  private String checksum(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is required but unavailable", e);
    }
  }
}
