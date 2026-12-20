-- Stage 3: screenshot idempotency column plus indexes used by the hot queries.

ALTER TABLE transactions ADD COLUMN IF NOT EXISTS image_hash VARCHAR(64);

-- Core query path: owner-scoped, date-range scans (list by month, trend, reports).
CREATE INDEX IF NOT EXISTS idx_transactions_owner_date ON transactions (owner_key, transaction_date);

-- Idempotency: one stored ledger row per (owner, screenshot content hash).
CREATE UNIQUE INDEX IF NOT EXISTS uk_transactions_owner_image_hash ON transactions (owner_key, image_hash);

CREATE INDEX IF NOT EXISTS idx_auth_sessions_user_id ON auth_sessions (user_id);
CREATE INDEX IF NOT EXISTS idx_auth_sessions_token_hash ON auth_sessions (token_hash);
