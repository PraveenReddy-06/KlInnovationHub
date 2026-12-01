-- Run once against MySQL before deploying the resubmission backend.
-- Back up the database first. Existing rows keep their status and have no assigned reviewer.
ALTER TABLE project
    MODIFY COLUMN status ENUM('PENDING_REVIEW','APPROVED','REJECTED','RESUBMIT') NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN assigned_reviewer_id INT NULL,
    ADD COLUMN revision_feedback VARCHAR(250) NULL,
    ADD COLUMN changes_requested_at DATETIME(6) NULL,
    ADD COLUMN resubmitted_at DATETIME(6) NULL;

ALTER TABLE group_project
    MODIFY COLUMN status ENUM('PENDING_REVIEW','APPROVED','REJECTED','RESUBMIT') NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN assigned_reviewer_id INT NULL,
    ADD COLUMN revision_feedback VARCHAR(250) NULL,
    ADD COLUMN changes_requested_at DATETIME(6) NULL,
    ADD COLUMN resubmitted_at DATETIME(6) NULL;

ALTER TABLE project_review
    MODIFY COLUMN previous_status ENUM('PENDING_REVIEW','APPROVED','REJECTED','RESUBMIT') NULL,
    MODIFY COLUMN new_status ENUM('PENDING_REVIEW','APPROVED','REJECTED','RESUBMIT') NULL;
