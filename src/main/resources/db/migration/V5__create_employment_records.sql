CREATE TABLE employment_records (
    employment_record_id uuid         NOT NULL DEFAULT gen_random_uuid(),
    assessment_id        uuid         NOT NULL,
    source_row_number    integer,
    record_ref           varchar(255) NOT NULL,
    role_title           varchar(500),
    employer             varchar(500),

    start_date          date,
    end_date            date,
    effective_end_date  date,
    hours_per_week      numeric(8,2),
    relevant_proportion numeric(5,4),
    working_arrangement varchar(255),
    practice_category   varchar(50),
    category_weight     numeric(4,3),
    description         text,

    -- What the submitter actually wrote, kept for audit against the normalised value.
    raw_start_date          varchar(255),
    raw_end_date            varchar(255),
    raw_hours_per_week      varchar(255),
    raw_relevant_proportion varchar(255),
    raw_practice_category   varchar(255),

    -- Calculated contribution. Null for a record excluded from calculation.
    period_days           integer,
    raw_period_hours      numeric(14,2),
    credited_period_hours numeric(14,2),
    qualifying_hours      numeric(14,2),
    is_concurrency_capped boolean NOT NULL DEFAULT false,
    capped_hours_removed  numeric(14,2),

    is_unassessable   boolean NOT NULL DEFAULT false,
    unassessable_issue text,

    CONSTRAINT pk_employment_records PRIMARY KEY (employment_record_id),
    CONSTRAINT fk_employment_records_assessment FOREIGN KEY (assessment_id)
        REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    CONSTRAINT ck_employment_records_record_ref CHECK (length(btrim(record_ref)) > 0),
    CONSTRAINT ck_employment_records_source_row CHECK (
        source_row_number IS NULL OR source_row_number > 0
    ),
    CONSTRAINT ck_employment_records_hours CHECK (
        hours_per_week IS NULL OR hours_per_week >= 0
    ),
    CONSTRAINT ck_employment_records_proportion CHECK (
        relevant_proportion IS NULL
        OR (relevant_proportion >= 0 AND relevant_proportion <= 1)
    ),
    CONSTRAINT ck_employment_records_category CHECK (
        practice_category IS NULL OR practice_category IN (
            'DIRECT_INVESTMENT_DECISION_MAKING',
            'INVESTMENT_SUPPORT_AND_ANALYSIS',
            'ACADEMIC_TEACHING_AND_RESEARCH',
            'UNRELATED_ACTIVITY'
        )
    ),
    CONSTRAINT ck_employment_records_category_weight CHECK (
        category_weight IS NULL OR category_weight IN (1.000, 0.600, 0.400, 0.000)
    ),
    -- An unassessable record must say why; an assessable one must not claim an issue.
    CONSTRAINT ck_employment_records_issue_present CHECK (
        (is_unassessable AND unassessable_issue IS NOT NULL)
        OR (NOT is_unassessable AND unassessable_issue IS NULL)
    )
);

-- Record Ref is unique within an assessment, which is what makes it usable as the
-- stable identifier in reasons and exported results.
CREATE UNIQUE INDEX uq_employment_records_assessment_record_ref
    ON employment_records (assessment_id, record_ref);
CREATE INDEX ix_employment_records_assessment
    ON employment_records (assessment_id);
CREATE INDEX ix_employment_records_unassessable
    ON employment_records (assessment_id) WHERE is_unassessable;
