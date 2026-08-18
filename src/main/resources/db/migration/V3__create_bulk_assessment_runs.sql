CREATE TABLE bulk_assessment_runs (
    bulk_assessment_run_id uuid         NOT NULL DEFAULT gen_random_uuid(),
    created_by_user_id     uuid         NOT NULL,
    source_file_name       varchar(255) NOT NULL,
    worksheet_name         varchar(255) NOT NULL,
    source_checksum        varchar(64),
    assessment_date        date         NOT NULL,
    calculation_version    varchar(100) NOT NULL,

    -- Reconciliation counts. Every submitted row must be accounted for by exactly
    -- one of the assessed / issue / excluded categories.
    source_row_count            integer NOT NULL DEFAULT 0,
    employment_record_count     integer NOT NULL DEFAULT 0,
    excluded_row_count          integer NOT NULL DEFAULT 0,
    applicant_count             integer NOT NULL DEFAULT 0,
    applicants_assessed_count   integer NOT NULL DEFAULT 0,
    applicants_unassessed_count integer NOT NULL DEFAULT 0,
    outcome_counts              jsonb   NOT NULL DEFAULT '{}'::jsonb,

    submitted_at timestamptz NOT NULL DEFAULT now(),

    CONSTRAINT pk_bulk_assessment_runs PRIMARY KEY (bulk_assessment_run_id),
    CONSTRAINT fk_bulk_runs_user FOREIGN KEY (created_by_user_id)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT ck_bulk_runs_source_file_name CHECK (length(btrim(source_file_name)) > 0),
    CONSTRAINT ck_bulk_runs_counts_non_negative CHECK (
        source_row_count >= 0
        AND employment_record_count >= 0
        AND excluded_row_count >= 0
        AND applicant_count >= 0
        AND applicants_assessed_count >= 0
        AND applicants_unassessed_count >= 0
    ),
    -- AC-14: received rows reconcile exactly to records plus excluded rows.
    CONSTRAINT ck_bulk_runs_rows_reconcile CHECK (
        source_row_count = employment_record_count + excluded_row_count
    )
);

CREATE INDEX ix_bulk_runs_user_submitted
    ON bulk_assessment_runs (created_by_user_id, submitted_at DESC);
