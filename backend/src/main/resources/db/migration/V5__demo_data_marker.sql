-- Explicit marker that records whether the demo data has been seeded.
--
-- Relying on "the database is empty" is not enough: per specs/login.md a user is created
-- automatically on the first login, so a user who logs in before the backend finishes seeding
-- leaves a single row in users and the demo data would never be seeded - the boards page would
-- stay empty forever. The marker makes the decision unambiguous and, being written in the same
-- transaction as the demo data, keeps the seed atomic and safe against concurrent backends.
CREATE TABLE demo_data_state (
    id       BOOLEAN PRIMARY KEY DEFAULT TRUE,
    seeded_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT demo_data_state_singleton CHECK (id)
);