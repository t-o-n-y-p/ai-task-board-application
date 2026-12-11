package com.taskboard.backend.config;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Marker repository for the demo-data seeding. The {@code demo_data_state} table is created by
 * {@code V5__demo_data_marker.sql} and normally holds a single row.
 */
public interface DemoDataStateRepository extends JpaRepository<DemoDataState, Boolean> {

    /**
     * Atomically claims the demo-data seeding: inserts the marker row only when it is not there yet
     * and reports how many rows were inserted. Being a single PostgreSQL
     * {@code INSERT ... ON CONFLICT DO NOTHING} statement, it guarantees that only one backend
     * seeds the demo data even when several instances start at the same time.
     */
    @Modifying
    @Query(
            value = "insert into demo_data_state (id, seeded_at) values (true, now()) on conflict (id) do nothing",
            nativeQuery = true)
    int claimIfAbsent();
}
