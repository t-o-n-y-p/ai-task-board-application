package com.taskboard.backend.board;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "cards")
public class Card {

    @Id
    @jakarta.persistence.Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @jakarta.persistence.Column(name = "column_id", nullable = false)
    private UUID columnId;

    @jakarta.persistence.Column(name = "name", nullable = false)
    private String name;

    @jakarta.persistence.Column(name = "description")
    private String description;

    @jakarta.persistence.Column(name = "assignee_id")
    private UUID assigneeId;

    /** Zero-based position among the cards of the column. */
    @jakarta.persistence.Column(name = "position", nullable = false)
    private int position;

    protected Card() {}

    public Card(UUID columnId, String name, String description, UUID assigneeId, int position) {
        this.id = UUID.randomUUID();
        this.columnId = columnId;
        this.name = name;
        this.description = description;
        this.assigneeId = assigneeId;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public UUID getColumnId() {
        return columnId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public UUID getAssigneeId() {
        return assigneeId;
    }

    public int getPosition() {
        return position;
    }

    public void update(String newName, String newDescription, UUID newAssigneeId) {
        this.name = newName;
        this.description = newDescription;
        this.assigneeId = newAssigneeId;
    }

    /** Moves the card to another column (or repositions it within the same one). */
    public void moveTo(UUID newColumnId, int newPosition) {
        this.columnId = newColumnId;
        this.position = newPosition;
    }

    public void setPosition(int newPosition) {
        this.position = newPosition;
    }
}
