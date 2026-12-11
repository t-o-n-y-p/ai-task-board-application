package com.taskboard.backend.config;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Single-row marker recording that the demo data has been seeded. The table is created by
 * {@code V5__demo_data_marker.sql}; the entity exists so that JPA knows about the table and can run
 * the claim query from {@link DemoDataStateRepository}.
 *
 * <p>The row is inserted atomically together with the demo data itself, so the seeding happens
 * exactly once even when several backend instances start at the same time.
 */
@Entity
@Table(name = "demo_data_state")
public class DemoDataState {

    /**
     * Singleton table: the primary key is always {@code true} (enforced by a CHECK constraint).
     * Spring Data requires a non-primitive id type, hence the wrapper.
     */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private Boolean id = Boolean.TRUE;

    @Column(name = "seeded_at", nullable = false, updatable = false)
    private Instant seededAt;

    protected DemoDataState() {}

    public DemoDataState(Instant seededAt) {
        this.seededAt = seededAt;
    }

    public Boolean getId() {
        return id;
    }

    public Instant getSeededAt() {
        return seededAt;
    }
}
