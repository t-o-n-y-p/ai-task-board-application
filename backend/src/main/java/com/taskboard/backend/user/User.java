package com.taskboard.backend.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** The name is always stored lowercased: user names are case-insensitive. */
@Entity
@Table(name = "users")
public class User {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, unique = true, length = 16)
    private String name;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    protected User() {}

    public User(String name, String passwordHash) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.passwordHash = passwordHash;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPasswordHash() {
        return passwordHash;
    }
}
