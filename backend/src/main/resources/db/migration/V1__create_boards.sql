CREATE TABLE boards (
    id   UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL
);

CREATE INDEX idx_boards_name ON boards (name);