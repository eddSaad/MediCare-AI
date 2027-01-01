-- Increased by a password change: tokens with another version are refused.
ALTER TABLE users ADD COLUMN token_version INTEGER DEFAULT 0 NOT NULL;
