-- Password reset now works by emailing a one-time code, so the security question is no longer collected.
ALTER TABLE users MODIFY COLUMN security_question VARCHAR(150) NULL;
ALTER TABLE users MODIFY COLUMN security_answer_hash VARCHAR(100) NULL;

CREATE TABLE password_resets (
  user_id BIGINT NOT NULL PRIMARY KEY,
  code_hash VARCHAR(100) NULL,
  code_expires_at TIMESTAMP NULL,
  attempts INT NOT NULL DEFAULT 0,
  token_hash VARCHAR(64) NULL,
  token_expires_at TIMESTAMP NULL,
  requested_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_password_resets_token ON password_resets (token_hash);
