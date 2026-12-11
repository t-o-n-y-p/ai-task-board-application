package com.taskboard.backend.board;

import java.util.UUID;

public class BoardColumnNotFoundException extends RuntimeException {

    public BoardColumnNotFoundException(UUID id) {
        super("Column not found: " + id);
    }
}
