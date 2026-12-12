package com.taskboard.backend.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Places a card on one board: the column it occupies on that board and its zero-based position
 * inside that column. The card content (name, description, assignee, labels) lives on the
 * {@link Card} itself, so the same card can be placed on several boards, each with its own
 * column and position (specs/entities.md). The database unique constraint (card_id, board_id)
 * allows a card at most one placement per board; the number of boards per card is capped in the
 * application layer ({@code CardService.MAX_BOARDS_PER_CARD}, specs/entities.md).
 */
@Entity
@Table(name = "card_placements")
public class CardPlacement {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "card_id", nullable = false, updatable = false)
    private UUID cardId;

    @Column(name = "board_id", nullable = false, updatable = false)
    private UUID boardId;

    @Column(name = "column_id", nullable = false)
    private UUID columnId;

    /** Zero-based position among the cards of the column. */
    @Column(name = "position", nullable = false)
    private int position;

    protected CardPlacement() {}

    public CardPlacement(UUID cardId, UUID boardId, UUID columnId, int position) {
        this.id = UUID.randomUUID();
        this.cardId = cardId;
        this.boardId = boardId;
        this.columnId = columnId;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCardId() {
        return cardId;
    }

    public UUID getBoardId() {
        return boardId;
    }

    public UUID getColumnId() {
        return columnId;
    }

    public int getPosition() {
        return position;
    }

    /** Moves the placement to another column of the same board (or repositions it within the same one). */
    public void moveTo(UUID newColumnId, int newPosition) {
        this.columnId = newColumnId;
        this.position = newPosition;
    }

    public void setPosition(int newPosition) {
        this.position = newPosition;
    }
}
