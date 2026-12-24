-- One-time MySQL migration for new solo and group submissions.
-- Inspect SHOW CREATE TABLE for both tables first. Skip objects already created
-- by Hibernate or an earlier deployment. Run before rolling out the new backend.
-- Existing rows keep NULL metadata, including any historical duplicate URLs.
ALTER TABLE project
    ADD COLUMN submitted_at DATETIME(6) NULL,
    ADD COLUMN submission_key VARCHAR(36) NULL,
    ADD COLUMN submission_fingerprint VARCHAR(64) NULL,
    ADD COLUMN active_repository VARCHAR(100) NULL,
    ADD UNIQUE INDEX uk_project_request (student_id, submission_key),
    ADD UNIQUE INDEX uk_project_repository (student_id, active_repository);

ALTER TABLE group_project
    ADD COLUMN submitted_at DATETIME(6) NULL,
    ADD COLUMN submission_key VARCHAR(36) NULL,
    ADD COLUMN submission_fingerprint VARCHAR(64) NULL,
    ADD COLUMN active_repository VARCHAR(100) NULL,
    ADD UNIQUE INDEX uk_group_project_request (team_lead, submission_key),
    ADD UNIQUE INDEX uk_group_project_repository (team_lead, active_repository);
