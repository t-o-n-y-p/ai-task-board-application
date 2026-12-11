package com.taskboard.backend.board;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardLabelRepository extends JpaRepository<CardLabel, CardLabel.CardLabelId> {

    List<CardLabel> findByCardId(UUID cardId);

    List<CardLabel> findByCardIdIn(List<UUID> cardIds);

    void deleteByCardId(UUID cardId);
}
