package com.taskboard.backend.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * The card content: name, description, assignee and labels (via {@link CardLabel}). Which boards
 * the card is shown on, in which column and at which position, is described by the per-board
 * {@link CardPlacement} rows, so one card can be placed on any number of boards while its content
 * stays shared (specs/v2/changes.md).
 */
@Entity
@Table(name = "cards")
public class Card {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "assignee_id")
    private UUID assigneeId;

    protected Card() {}

    public Card(String name, String description, UUID assigneeId) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.description = description;
        this.assigneeId = assigneeId;
    }

    public UUID getId() {
        return id;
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

    public void update(String newName, String newDescription, UUID newAssigneeId) {
        this.name = newName;
        this.description = newDescription;
        this.assigneeId = newAssigneeId;
    }
}
