CREATE TABLE board_columns (
    id       UUID PRIMARY KEY,
    board_id UUID         NOT NULL REFERENCES boards (id) ON DELETE CASCADE,
    name     VARCHAR(255) NOT NULL,
    position INTEGER      NOT NULL
);

CREATE INDEX idx_board_columns_board ON board_columns (board_id);