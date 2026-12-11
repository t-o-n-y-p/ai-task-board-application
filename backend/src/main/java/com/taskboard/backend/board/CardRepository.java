package com.taskboard.backend.board;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardRepository extends JpaRepository<Card, UUID> {

    List<Card> findByColumnIdOrderByPositionAsc(UUID columnId);

    List<Card> findByColumnIdInOrderByPositionAsc(List<UUID> columnIds);

    long countByColumnId(UUID columnId);
}
