-- V3: Transactions table
-- Append-only ledger of payment events. Records are NEVER updated or deleted after insert —
-- this is the immutable source of truth for spending history.
--
-- Index rationale (each index targets a concrete query pattern):
--
--   idx_tx_card_created (card_id, created_at DESC)
--     → GET /transactions?cardId=X  (default sort: createdAt desc, no category filter)
--       Covers the most common listing query. Postgres can satisfy the sort from the index,
--       avoiding a sort node entirely. Partial pages are served via index range scan.
--
--   idx_tx_card_category (card_id, category)
--     → GET /transactions?cardId=X&category=DINING  (category filter, any date order)
--       Also used by GET /users/{id}/summary for per-category subtotals — the planner
--       uses this index to cluster rows by category before aggregation.
--
--   idx_tx_card_category_created (card_id, category, created_at)
--     → GET /transactions?cardId=X&category=DINING&from=...&to=...
--       Three-column composite covers the full filter: cardId equality + category equality
--       + created_at range. The planner prefers this over the two-column alternatives when
--       all three predicates are present.
--
-- Note: (card_id) alone is NOT a standalone index — idx_tx_card_created is a superset
-- and the planner will use it for bare cardId lookups thanks to the leading column rule.

CREATE TABLE transactions (
    id            UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    card_id       UUID           NOT NULL,
    merchant_name VARCHAR(200)   NOT NULL,
    amount        NUMERIC(19, 2) NOT NULL,
    currency      VARCHAR(3)     NOT NULL,
    category      VARCHAR(20)    NOT NULL DEFAULT 'OTHER',
    status        VARCHAR(16)    NOT NULL DEFAULT 'PENDING',
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),

    CONSTRAINT fk_transactions_card    FOREIGN KEY (card_id) REFERENCES cards (id),
    CONSTRAINT chk_tx_amount_positive  CHECK (amount > 0),
    CONSTRAINT chk_tx_category         CHECK (category IN (
                                            'GROCERIES', 'DINING', 'TRANSPORT', 'ENTERTAINMENT',
                                            'SHOPPING', 'HEALTH', 'TRAVEL', 'UTILITIES', 'OTHER'
                                        )),
    CONSTRAINT chk_tx_status           CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);

-- Paginated listing by card, default sort createdAt DESC
CREATE INDEX idx_tx_card_created          ON transactions (card_id, created_at DESC);

-- Category filter (and summary aggregation by category)
CREATE INDEX idx_tx_card_category         ON transactions (card_id, category);

-- Category + date range filter (most selective composite for filtered queries)
CREATE INDEX idx_tx_card_category_created ON transactions (card_id, category, created_at);

COMMENT ON TABLE  transactions              IS 'Immutable append-only ledger of payment transactions.';
COMMENT ON COLUMN transactions.category     IS 'AI-resolved or cache-resolved merchant category.';
COMMENT ON COLUMN transactions.status       IS 'PENDING during split-phase; COMPLETED or FAILED at resolution.';
COMMENT ON COLUMN transactions.merchant_name IS 'Raw merchant name as submitted; normalized form used only internally for caching.';
