-- V4: Seed data
-- 2 users, 3 cards, 8 transactions spread across multiple categories.
-- Useful for manual testing and GET /users/{id}/summary validation.
-- UUIDs are hard-coded so integration tests can rely on known IDs.

-- ── Users ─────────────────────────────────────────────────────────────────────

INSERT INTO users (id, name, email, created_at) VALUES
    ('a1b2c3d4-0001-0001-0001-000000000001', 'Alice Smith',  'alice@example.com', '2025-01-10 09:00:00+00'),
    ('a1b2c3d4-0002-0002-0002-000000000002', 'Bob Johnson',  'bob@example.com',   '2025-01-15 11:30:00+00');

-- ── Cards ─────────────────────────────────────────────────────────────────────
-- Alice has 2 cards (PLN + GBP); Bob has 1 card (PLN).
-- Balances reflect seed transactions below so the CHECK constraint holds.

INSERT INTO cards (id, user_id, card_number_masked, status, balance, currency, version, created_at) VALUES
    ('b1b2c3d4-0001-0001-0001-000000000001', 'a1b2c3d4-0001-0001-0001-000000000001',
     '**** **** **** 1111', 'ACTIVE',   650.00, 'PLN', 0, '2025-01-11 10:00:00+00'),

    ('b1b2c3d4-0002-0002-0002-000000000002', 'a1b2c3d4-0001-0001-0001-000000000001',
     '**** **** **** 2222', 'BLOCKED',  200.00, 'GBP', 0, '2025-01-12 10:00:00+00'),

    ('b1b2c3d4-0003-0003-0003-000000000003', 'a1b2c3d4-0002-0002-0002-000000000002',
     '**** **** **** 3333', 'ACTIVE',   420.00, 'PLN', 0, '2025-01-16 09:00:00+00');

-- ── Transactions ──────────────────────────────────────────────────────────────
-- All COMPLETED (PENDING is transient — no seed rows should be in that state).
-- Alice card 1: 5 transactions across GROCERIES, DINING, TRANSPORT, ENTERTAINMENT
-- Alice card 2 (blocked): 1 historical transaction (before it was blocked)
-- Bob card 3: 2 transactions across SHOPPING, HEALTH

INSERT INTO transactions (id, card_id, merchant_name, amount, currency, category, status, created_at) VALUES

    -- Alice, card 1 (PLN)
    ('c1000000-0001-0001-0001-000000000001', 'b1b2c3d4-0001-0001-0001-000000000001',
     'Biedronka',        85.50,  'PLN', 'GROCERIES',     'COMPLETED', '2025-02-01 08:30:00+00'),

    ('c1000000-0001-0001-0001-000000000002', 'b1b2c3d4-0001-0001-0001-000000000001',
     'Starbucks',        24.00,  'PLN', 'DINING',        'COMPLETED', '2025-02-03 12:00:00+00'),

    ('c1000000-0001-0001-0001-000000000003', 'b1b2c3d4-0001-0001-0001-000000000001',
     'Uber',             38.00,  'PLN', 'TRANSPORT',     'COMPLETED', '2025-02-05 18:15:00+00'),

    ('c1000000-0001-0001-0001-000000000004', 'b1b2c3d4-0001-0001-0001-000000000001',
     'Netflix',          52.50,  'PLN', 'ENTERTAINMENT', 'COMPLETED', '2025-02-10 20:00:00+00'),

    ('c1000000-0001-0001-0001-000000000005', 'b1b2c3d4-0001-0001-0001-000000000001',
     'Żabka',            50.00,  'PLN', 'GROCERIES',     'COMPLETED', '2025-02-15 07:45:00+00'),

    -- Alice, card 2 (GBP — now blocked, but historical transaction is valid)
    ('c1000000-0002-0002-0002-000000000001', 'b1b2c3d4-0002-0002-0002-000000000002',
     'Sainsbury''s',    100.00,  'GBP', 'GROCERIES',     'COMPLETED', '2025-02-20 14:00:00+00'),

    -- Bob, card 3 (PLN)
    ('c1000000-0003-0003-0003-000000000001', 'b1b2c3d4-0003-0003-0003-000000000003',
     'Zalando',         180.00,  'PLN', 'SHOPPING',      'COMPLETED', '2025-02-22 16:30:00+00'),

    ('c1000000-0003-0003-0003-000000000002', 'b1b2c3d4-0003-0003-0003-000000000003',
     'LUX MED',         240.00,  'PLN', 'HEALTH',        'COMPLETED', '2025-02-25 11:00:00+00');
