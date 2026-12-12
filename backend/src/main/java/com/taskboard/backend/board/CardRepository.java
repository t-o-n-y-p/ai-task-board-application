package com.taskboard.backend.board;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CardRepository extends JpaRepository<Card, UUID> {

    /** Cards whose placements were all removed (e.g. their column was deleted). */
    @Query("select c from Card c where not exists (select 1 from CardPlacement p where p.cardId = c.id)")
    List<Card> findWithoutPlacements();
}
