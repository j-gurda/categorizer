-- V2: Cards table
-- Represents a payment card owned by a user.
--
-- Design notes:
--   • balance is a materialized/cached aggregation of the append-only transactions table.
--     It is NOT the source of truth — transactions are — but it avoids a full SUM() scan
--     on every balance check. It is updated atomically alongside each transaction insert
--     inside a single short-lived DB transaction (Phase 3 of the split-phase flow).
--   • card_number_masked stores only the last 4 digits visible form (e.g. "**** **** **** 1234").
--     The full PAN is NEVER persisted — generated in memory, shown once, discarded.
--   • version is the JPA @Version column for optimistic locking. Concurrent updates to
--     balance increment this; a stale writer gets ObjectOptimisticLockingFailureException,
--     which triggers a @Retryable up to 2 times before returning 409 CONCURRENT_MODIFICATION.
--   • status uses a VARCHAR CHECK rather than a Postgres enum type so that adding new
--     statuses only requires a Flyway migration, not a type ALTER (which requires an
--     exclusive lock in older Postgres versions).

CREATE TABLE cards (
    id                 UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID           NOT NULL,
    card_number_masked VARCHAR(24)    NOT NULL,
    status             VARCHAR(16)    NOT NULL DEFAULT 'ACTIVE',
    balance            NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    currency           CHAR(3)        NOT NULL,
    version            BIGINT         NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT fk_cards_user    FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT chk_cards_status CHECK (status IN ('ACTIVE', 'BLOCKED')),
    CONSTRAINT chk_cards_balance CHECK (balance >= 0)
);

-- idx_cards_user_id: supports GET /cards?userId=... and the FK join when loading a user's cards.
-- Cardinality: many cards per user, so this index is selective enough to be useful.
CREATE INDEX idx_cards_user_id ON cards (user_id);

COMMENT ON TABLE  cards                    IS 'Payment cards owned by users.';
COMMENT ON COLUMN cards.card_number_masked IS 'Only the masked form is stored (e.g. "**** **** **** 1234"). Full PAN is never persisted.';
COMMENT ON COLUMN cards.balance            IS 'Materialized balance cache. Updated atomically with each transaction insert.';
COMMENT ON COLUMN cards.version            IS 'JPA @Version column for optimistic locking on concurrent balance updates.';
COMMENT ON COLUMN cards.currency           IS 'ISO 4217 three-letter currency code (e.g. PLN, GBP, USD).';
