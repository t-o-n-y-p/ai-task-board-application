package com.taskboard.backend.board;

import java.util.UUID;

public class CardNotFoundException extends RuntimeException {

    public CardNotFoundException(UUID id) {
        super("Card not found: " + id);
    }
}
