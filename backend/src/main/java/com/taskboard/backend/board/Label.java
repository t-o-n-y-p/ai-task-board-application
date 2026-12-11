package com.taskboard.backend.board;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "labels")
public class Label {

    @Id
    @jakarta.persistence.Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @jakarta.persistence.Column(name = "name", nullable = false, unique = true)
    private String name;

    protected Label() {}

    public Label(String name) {
        this.id = UUID.randomUUID();
        this.name = name;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
