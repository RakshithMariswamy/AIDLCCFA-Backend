package org.cfa.qpa.assessment.repo;

import java.util.Optional;
import java.util.UUID;
import org.cfa.qpa.assessment.entity.Assessment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface AssessmentRepository
    extends JpaRepository<Assessment, UUID>, JpaSpecificationExecutor<Assessment> {

  /**
   * Loads a snapshot for one owner.
   *
   * <p>Ownership is part of the query rather than a check afterwards, so another user's
   * assessment is indistinguishable from one that does not exist.
   *
   * <p>Only the records are fetched eagerly. Fetching the reasons in the same query too
   * would ask Hibernate to join two ordered collections at once, which it cannot do; the
   * reasons are loaded by a second query inside the same read-only transaction.
   */
  @EntityGraph(attributePaths = "employmentRecords")
  Optional<Assessment> findByAssessmentIdAndCreatedByUserId(UUID assessmentId, UUID userId);

  Page<Assessment> findByCreatedByUserId(UUID userId, Pageable pageable);

  @Query(
      """
      select a from Assessment a
      where a.bulkAssessmentRunId = :runId
      order by a.applicantRef asc
      """)
  java.util.List<Assessment> findByBulkAssessmentRunIdOrderByApplicantRef(UUID runId);
}
