-- V1: Users table
-- Simple identity table. email is the natural unique key for deduplication.
-- UUID primary key avoids sequential ID enumeration and is safe to expose in APIs.

CREATE TABLE users (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    name       VARCHAR(100) NOT NULL,
    email      VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_users_email UNIQUE (email)
);

COMMENT ON TABLE  users            IS 'Platform users who own payment cards.';
COMMENT ON COLUMN users.id         IS 'Surrogate UUID PK — safe to expose in REST URIs.';
COMMENT ON COLUMN users.email      IS 'Unique contact address; used for deduplication on sign-up.';
COMMENT ON COLUMN users.created_at IS 'Wall-clock time of record creation (with time zone).';
