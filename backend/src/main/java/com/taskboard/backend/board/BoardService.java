package com.taskboard.backend.board;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BoardService {

    /** Name first, id as tiebreaker: stable pagination without duplicates or lost items. */
    private static final Sort STABLE_SORT = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));

    /** Hard limit for board name suggestions (specs/board.md). */
    private static final int MAX_SUGGESTIONS = 5;

    private final BoardRepository boardRepository;

    public BoardService(BoardRepository boardRepository) {
        this.boardRepository = boardRepository;
    }

    @Transactional(readOnly = true)
    public Page<Board> list(int page, int size) {
        return boardRepository.findAll(PageRequest.of(page, size, STABLE_SORT));
    }

    /**
     * Suggests boards whose names case-insensitively start with the given prefix, at most 5,
     * excluding the board with excludeBoardId (the current board cannot be picked,
     * specs/board.md «Карточка на нескольких досках»).
     */
    @Transactional(readOnly = true)
    public List<Board> suggest(String prefix, UUID excludeBoardId) {
        if (prefix == null || prefix.isBlank()) {
            return List.of();
        }
        return boardRepository.findByNameStartingWith(prefix.trim(), excludeBoardId).stream()
                .limit(MAX_SUGGESTIONS)
                .toList();
    }

    @Transactional
    public Board create(String name) {
        return boardRepository.save(new Board(validateName(name)));
    }

    @Transactional
    public Board rename(UUID id, String name) {
        Board board = boardRepository.findById(id).orElseThrow(() -> new BoardNotFoundException(id));
        board.rename(validateName(name));
        return board;
    }

    @Transactional
    public void delete(UUID id) {
        if (!boardRepository.existsById(id)) {
            throw new BoardNotFoundException(id);
        }
        boardRepository.deleteById(id);
    }

    private String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Board name must not be blank");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("Board name must be at most 255 characters");
        }
        return trimmed;
    }
}
