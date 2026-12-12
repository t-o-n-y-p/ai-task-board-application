-- v2: separate a card's content from its placement on a board.
-- The card content (name, description, assignee, labels) lives in cards; every board a card
-- is shown on gets one row here with its own column and position. The unique constraint
-- allows a card at most one placement per board but does not cap the number of boards, so
-- the schema stays extensible (specs/v2/changes.md).

CREATE TABLE card_placements (
    id        UUID PRIMARY KEY,
    card_id   UUID    NOT NULL REFERENCES cards (id) ON DELETE CASCADE,
    board_id  UUID    NOT NULL REFERENCES boards (id) ON DELETE CASCADE,
    column_id UUID    NOT NULL REFERENCES board_columns (id) ON DELETE CASCADE,
    position  INTEGER NOT NULL,
    CONSTRAINT uq_card_placements_card_board UNIQUE (card_id, board_id)
);

CREATE INDEX idx_card_placements_board ON card_placements (board_id);
CREATE INDEX idx_card_placements_column ON card_placements (column_id);

-- Data migration: every v1 card keeps its column and position and is placed on the board
-- that owns its column, so all existing data and relations survive the upgrade.
INSERT INTO card_placements (id, card_id, board_id, column_id, position)
SELECT gen_random_uuid(), c.id, col.board_id, c.column_id, c.position
FROM cards c
         JOIN board_columns col ON col.id = c.column_id;

ALTER TABLE cards
    DROP COLUMN column_id,
    DROP COLUMN position;