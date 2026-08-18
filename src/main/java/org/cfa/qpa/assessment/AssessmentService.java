package org.cfa.qpa.assessment;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.cfa.qpa.assessment.calculation.ApplicantAssessment;
import org.cfa.qpa.assessment.calculation.AssessmentCalculationService;
import org.cfa.qpa.assessment.domain.AssessmentOutcome;
import org.cfa.qpa.assessment.dto.AssessmentDtos;
import org.cfa.qpa.assessment.entity.Assessment;
import org.cfa.qpa.assessment.repo.AssessmentRepository;
import org.cfa.qpa.assessment.validation.SubmittedRecord;
import org.cfa.qpa.common.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates single-case assessment and history retrieval.
 *
 * <p>Calculation is delegated to the shared engine, never reimplemented here, so this
 * path and the bulk path cannot drift apart.
 */
@Service
public class AssessmentService {

  private static final Logger log = LoggerFactory.getLogger(AssessmentService.class);

  private final AssessmentCalculationService calculationService;
  private final AssessmentPersistenceService persistenceService;
  private final AssessmentRepository assessmentRepository;
  private final AssessmentMapper mapper;
  private final Clock clock;

  public AssessmentService(
      AssessmentCalculationService calculationService,
      AssessmentPersistenceService persistenceService,
      AssessmentRepository assessmentRepository,
      AssessmentMapper mapper,
      Clock clock) {
    this.calculationService = calculationService;
    this.persistenceService = persistenceService;
    this.assessmentRepository = assessmentRepository;
    this.mapper = mapper;
    this.clock = clock;
  }

  /** Assesses one typed applicant, persists the snapshot, and returns the result. */
  @Transactional
  public AssessmentDtos.AssessmentResponse assessSingle(
      AssessmentDtos.SingleAssessmentRequest request, UUID userId) {

    LocalDate assessmentDate =
        request.assessmentDate() != null ? request.assessmentDate() : LocalDate.now(clock);

    List<SubmittedRecord> submitted = mapper.toSubmittedRecords(request.employmentRecords());
    ApplicantAssessment assessment =
        calculationService.assess(request.applicantRef(), submitted, assessmentDate);

    Assessment entity =
        assessmentRepository.save(
            persistenceService.toEntity(
                assessment,
                submitted,
                userId,
                AssessmentPersistenceService.SOURCE_SINGLE,
                null));

    // Applicant references are business data, so the log records the assessment, not
    // the applicant's declared employment history.
    log.info(
        "Persisted single assessment {} with outcome {}",
        entity.getAssessmentId(),
        entity.getOutcome());

    return mapper.toResponse(entity);
  }

  /**
   * Loads one stored snapshot the caller owns.
   *
   * @throws ResourceNotFoundException when it does not exist or belongs to someone else
   */
  @Transactional(readOnly = true)
  public AssessmentDtos.AssessmentResponse getAssessment(UUID assessmentId, UUID userId) {
    return assessmentRepository
        .findByAssessmentIdAndCreatedByUserId(assessmentId, userId)
        .map(mapper::toResponse)
        .orElseThrow(() -> new ResourceNotFoundException("Assessment not found."));
  }

  /**
   * Lists the caller's own assessments, newest first.
   *
   * <p>Ownership is applied as a filter in the query rather than checked afterwards, so
   * another user's assessment can never appear in a page or a count.
   */
  @Transactional(readOnly = true)
  public AssessmentDtos.PagedResponse<AssessmentDtos.AssessmentListItemDto> listAssessments(
      UUID userId,
      Integer page,
      Integer size,
      String sourceType,
      String outcome,
      String applicantRef,
      String sort) {

    Pageable pageable =
        PageRequest.of(
            AssessmentDtos.Paging.requirePage(page),
            AssessmentDtos.Paging.clampSize(size),
            parseSort(sort));

    Specification<Assessment> specification = ownedBy(userId);
    if (sourceType != null && !sourceType.isBlank()) {
      specification = specification.and(hasSourceType(sourceType));
    }
    if (outcome != null && !outcome.isBlank()) {
      specification = specification.and(hasOutcome(mapper.parseOutcome(outcome)));
    }
    if (applicantRef != null && !applicantRef.isBlank()) {
      specification = specification.and(hasApplicantRef(applicantRef.trim()));
    }

    Page<Assessment> results = assessmentRepository.findAll(specification, pageable);

    return new AssessmentDtos.PagedResponse<>(
        results.getContent().stream().map(mapper::toListItem).toList(),
        new AssessmentDtos.PageDto(
            results.getNumber(),
            results.getSize(),
            results.getTotalElements(),
            results.getTotalPages()));
  }

  private Specification<Assessment> ownedBy(UUID userId) {
    return (root, query, builder) -> builder.equal(root.get("createdByUserId"), userId);
  }

  private Specification<Assessment> hasSourceType(String sourceType) {
    String normalised = sourceType.trim().toUpperCase(java.util.Locale.ROOT);
    if (!normalised.equals(AssessmentPersistenceService.SOURCE_SINGLE)
        && !normalised.equals(AssessmentPersistenceService.SOURCE_BULK)) {
      throw new IllegalArgumentException("sourceType must be SINGLE or BULK");
    }
    return (root, query, builder) -> builder.equal(root.get("sourceType"), normalised);
  }

  private Specification<Assessment> hasOutcome(AssessmentOutcome outcome) {
    return (root, query, builder) -> builder.equal(root.get("outcome"), outcome);
  }

  private Specification<Assessment> hasApplicantRef(String applicantRef) {
    return (root, query, builder) -> builder.equal(root.get("applicantRef"), applicantRef);
  }

  /** Only {@code submittedAt} may be sorted on; anything else is a 400. */
  private Sort parseSort(String sort) {
    if (sort == null || sort.isBlank()) {
      return Sort.by(Sort.Direction.DESC, "submittedAt");
    }
    String[] parts = sort.split(",");
    String field = parts[0].trim();
    if (!field.equals("submittedAt")) {
      throw new IllegalArgumentException("sort field must be submittedAt");
    }
    Sort.Direction direction = Sort.Direction.DESC;
    if (parts.length > 1) {
      String requested = parts[1].trim().toLowerCase(java.util.Locale.ROOT);
      if (requested.equals("asc")) {
        direction = Sort.Direction.ASC;
      } else if (!requested.equals("desc")) {
        throw new IllegalArgumentException("sort direction must be asc or desc");
      }
    }
    return Sort.by(direction, field);
  }
}
