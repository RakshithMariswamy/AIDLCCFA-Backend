CREATE TABLE assessment_reasons (
    assessment_reason_id uuid         NOT NULL DEFAULT gen_random_uuid(),
    assessment_id        uuid         NOT NULL,
    employment_record_id uuid,
    sequence_number      integer      NOT NULL,
    reason_code          varchar(100) NOT NULL,
    record_ref           varchar(255),
    message              text         NOT NULL,

    CONSTRAINT pk_assessment_reasons PRIMARY KEY (assessment_reason_id),
    CONSTRAINT fk_assessment_reasons_assessment FOREIGN KEY (assessment_id)
        REFERENCES assessments (assessment_id) ON DELETE CASCADE,
    -- SET NULL rather than CASCADE: losing the record link must not delete the
    -- explanation an assessor already gave an applicant.
    CONSTRAINT fk_assessment_reasons_record FOREIGN KEY (employment_record_id)
        REFERENCES employment_records (employment_record_id) ON DELETE SET NULL,
    CONSTRAINT ck_assessment_reasons_sequence CHECK (sequence_number > 0),
    CONSTRAINT ck_assessment_reasons_message CHECK (length(btrim(message)) > 0)
);

CREATE UNIQUE INDEX uq_assessment_reasons_assessment_sequence
    ON assessment_reasons (assessment_id, sequence_number);
CREATE INDEX ix_assessment_reasons_record
    ON assessment_reasons (employment_record_id);
