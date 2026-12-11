CREATE TABLE users (
    id            UUID PRIMARY KEY,
    name          VARCHAR(16)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL
);