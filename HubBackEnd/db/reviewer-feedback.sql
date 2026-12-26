-- Apply before deploying the feedback backend when Hibernate schema updates are disabled.
CREATE TABLE IF NOT EXISTS reviewer_feedback (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reviewer_id INT NOT NULL,
    content VARCHAR(500) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_reviewer_feedback_reviewer UNIQUE (reviewer_id),
    CONSTRAINT fk_reviewer_feedback_reviewer FOREIGN KEY (reviewer_id)
        REFERENCES reviewer (reviewer_id) ON DELETE CASCADE,
    INDEX idx_reviewer_feedback_updated (updated_at, id)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4;
