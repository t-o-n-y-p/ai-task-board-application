package com.taskboard.backend.board;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * A board column. Named BoardColumn (not Column) to avoid clashing with the JPA
 * {@code @Column} annotation; the table is board_columns because "column" is SQL-reserved.
 */
@Entity
@Table(name = "board_columns")
public class BoardColumn {

    @Id
    @jakarta.persistence.Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @jakarta.persistence.Column(name = "board_id", nullable = false, updatable = false)
    private UUID boardId;

    @jakarta.persistence.Column(name = "name", nullable = false)
    private String name;

    /** Zero-based position among the columns of the board. */
    @jakarta.persistence.Column(name = "position", nullable = false)
    private int position;

    protected BoardColumn() {}

    public BoardColumn(UUID boardId, String name, int position) {
        this.id = UUID.randomUUID();
        this.boardId = boardId;
        this.name = name;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBoardId() {
        return boardId;
    }

    public String getName() {
        return name;
    }

    public int getPosition() {
        return position;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public void setPosition(int newPosition) {
        this.position = newPosition;
    }
}
