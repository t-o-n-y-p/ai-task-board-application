package com.taskboard.backend.board;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardPlacementRepository extends JpaRepository<CardPlacement, UUID> {

    List<CardPlacement> findByBoardId(UUID boardId);

    List<CardPlacement> findByCardId(UUID cardId);

    /** All placements of the given cards in one query (used to count boards per card). */
    List<CardPlacement> findByCardIdIn(Collection<UUID> cardIds);

    List<CardPlacement> findByColumnIdOrderByPositionAsc(UUID columnId);

    Optional<CardPlacement> findByCardIdAndBoardId(UUID cardId, UUID boardId);

    long countByColumnId(UUID columnId);

    long countByCardId(UUID cardId);
}
