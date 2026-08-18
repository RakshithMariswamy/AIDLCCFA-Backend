-- Every row read from the submitted worksheet, including the ones that produced no
-- employment record. This is what makes the AC-14 reconciliation provable: a row is
-- never dropped, it is classified.
CREATE TABLE bulk_run_rows (
    bulk_run_row_id        uuid        NOT NULL DEFAULT gen_random_uuid(),
    bulk_assessment_run_id uuid        NOT NULL,
    source_row_number      integer     NOT NULL,
    row_status             varchar(30) NOT NULL,
    applicant_ref          varchar(255),
    record_ref             varchar(255),
    exclusion_reason       text,
    raw_row                jsonb       NOT NULL DEFAULT '{}'::jsonb,

    CONSTRAINT pk_bulk_run_rows PRIMARY KEY (bulk_run_row_id),
    CONSTRAINT fk_bulk_run_rows_run FOREIGN KEY (bulk_assessment_run_id)
        REFERENCES bulk_assessment_runs (bulk_assessment_run_id) ON DELETE CASCADE,
    CONSTRAINT ck_bulk_run_rows_source_row CHECK (source_row_number > 0),
    CONSTRAINT ck_bulk_run_rows_status CHECK (row_status IN (
        'EMPLOYMENT_RECORD',  -- became a record on an applicant assessment
        'EXCLUDED_BLANK',     -- blank row from the joined export
        'EXCLUDED_TOTALS',    -- hand-added totals row at the bottom
        'EXCLUDED_NO_APPLICANT_REF'
    )),
    -- An excluded row must say why it was excluded.
    CONSTRAINT ck_bulk_run_rows_exclusion_reason CHECK (
        row_status = 'EMPLOYMENT_RECORD' OR exclusion_reason IS NOT NULL
    )
);

CREATE UNIQUE INDEX uq_bulk_run_rows_run_source_row
    ON bulk_run_rows (bulk_assessment_run_id, source_row_number);
CREATE INDEX ix_bulk_run_rows_run_status
    ON bulk_run_rows (bulk_assessment_run_id, row_status);
