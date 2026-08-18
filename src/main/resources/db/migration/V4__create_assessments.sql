CREATE TABLE assessments (
    assessment_id          uuid         NOT NULL DEFAULT gen_random_uuid(),
    created_by_user_id     uuid         NOT NULL,
    bulk_assessment_run_id uuid,
    applicant_ref          varchar(255) NOT NULL,
    source_type            varchar(10)  NOT NULL,
    outcome                varchar(30)  NOT NULL,
    assessment_date        date         NOT NULL,
    calculation_version    varchar(100) NOT NULL,

    -- Nullable: an applicant with no assessable record has no measured total, and
    -- storing 0 would misrepresent "not measured" as "measured as none".
    qualifying_hours                   numeric(14,2),
    practice_span_months               integer,
    direct_qualifying_hours            numeric(14,2),
    direct_qualifying_hours_proportion numeric(7,6),
    hours_shortfall                    numeric(14,2),
    months_shortfall                   integer,

    record_count              integer NOT NULL,
    unassessable_record_count integer NOT NULL DEFAULT 0,

    submitted_at timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT pk_assessments PRIMARY KEY (assessment_id),
    CONSTRAINT fk_assessments_user FOREIGN KEY (created_by_user_id)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessments_bulk_run FOREIGN KEY (bulk_assessment_run_id)
        REFERENCES bulk_assessment_runs (bulk_assessment_run_id) ON DELETE CASCADE,

    CONSTRAINT ck_assessments_applicant_ref CHECK (length(btrim(applicant_ref)) > 0),
    CONSTRAINT ck_assessments_source_type CHECK (source_type IN ('SINGLE', 'BULK')),
    CONSTRAINT ck_assessments_outcome CHECK (outcome IN (
        'QUALIFIED',
        'SHORT_OF_HOURS',
        'SHORT_OF_DURATION',
        'INSUFFICIENT_RELEVANCE',
        'INCOMPLETE',
        'MANUAL_REVIEW'
    )),
    -- A single assessment has no parent run; a bulk assessment always has one.
    CONSTRAINT ck_assessments_single_has_no_run CHECK (
        source_type <> 'SINGLE' OR bulk_assessment_run_id IS NULL
    ),
    CONSTRAINT ck_assessments_bulk_has_run CHECK (
        source_type <> 'BULK' OR bulk_assessment_run_id IS NOT NULL
    ),
    CONSTRAINT ck_assessments_record_count CHECK (record_count >= 1),
    CONSTRAINT ck_assessments_unassessable_count CHECK (
        unassessable_record_count >= 0 AND unassessable_record_count <= record_count
    ),
    CONSTRAINT ck_assessments_measures_non_negative CHECK (
        (qualifying_hours IS NULL OR qualifying_hours >= 0)
        AND (practice_span_months IS NULL OR practice_span_months >= 0)
        AND (direct_qualifying_hours IS NULL OR direct_qualifying_hours >= 0)
        AND (direct_qualifying_hours_proportion IS NULL
             OR (direct_qualifying_hours_proportion >= 0
                 AND direct_qualifying_hours_proportion <= 1))
    )
);

CREATE INDEX ix_assessments_user_submitted
    ON assessments (created_by_user_id, submitted_at DESC);
CREATE INDEX ix_assessments_user_applicant
    ON assessments (created_by_user_id, applicant_ref);
CREATE INDEX ix_assessments_applicant_submitted
    ON assessments (applicant_ref, submitted_at DESC);
CREATE INDEX ix_assessments_bulk_run
    ON assessments (bulk_assessment_run_id);
CREATE INDEX ix_assessments_user_source_outcome_submitted
    ON assessments (created_by_user_id, source_type, outcome, submitted_at DESC);
