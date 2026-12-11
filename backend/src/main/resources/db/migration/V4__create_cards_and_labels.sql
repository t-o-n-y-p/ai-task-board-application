CREATE TABLE labels (
    id   UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE
);

CREATE TABLE cards (
    id          UUID PRIMARY KEY,
    column_id   UUID         NOT NULL REFERENCES board_columns (id) ON DELETE CASCADE,
    name        VARCHAR(255) NOT NULL,
    description TEXT,
    assignee_id UUID REFERENCES users (id) ON DELETE SET NULL,
    position    INTEGER      NOT NULL
);

CREATE INDEX idx_cards_column ON cards (column_id);
CREATE INDEX idx_cards_assignee ON cards (assignee_id);

CREATE TABLE card_labels (
    card_id UUID NOT NULL REFERENCES cards (id) ON DELETE CASCADE,
    label_id UUID NOT NULL REFERENCES labels (id) ON DELETE CASCADE,
    PRIMARY KEY (card_id, label_id)
);