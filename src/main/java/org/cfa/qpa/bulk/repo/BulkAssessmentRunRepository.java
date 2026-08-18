package org.cfa.qpa.bulk.repo;

import java.util.Optional;
import java.util.UUID;
import org.cfa.qpa.bulk.entity.BulkAssessmentRun;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BulkAssessmentRunRepository extends JpaRepository<BulkAssessmentRun, UUID> {

  /**
   * Loads a run the caller owns.
   *
   * <p>Ownership is in the query, so another user's run is indistinguishable from one
   * that does not exist.
   */
  Optional<BulkAssessmentRun> findByBulkAssessmentRunIdAndCreatedByUserId(
      UUID bulkAssessmentRunId, UUID userId);
}
