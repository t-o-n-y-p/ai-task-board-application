package com.taskboard.backend.board;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BoardRepository extends JpaRepository<Board, UUID> {

    /** Pessimistic lock used to serialize column-count checks when adding columns. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Board b where b.id = :id")
    Optional<Board> findByIdForUpdate(UUID id);

    /**
     * Case-insensitive prefix search for board name suggestions (specs/board.md «Карточка на
     * нескольких досках»), ordered by name with a stable id tiebreaker. When excludeId is given,
     * that board is not suggested (the current board cannot be picked).
     */
    @Query("""
            select b from Board b
            where lower(b.name) like lower(concat(:prefix, '%'))
              and (:excludeId is null or b.id <> :excludeId)
            order by b.name asc, b.id asc
            """)
    List<Board> findByNameStartingWith(@Param("prefix") String prefix, @Param("excludeId") UUID excludeId);
}
