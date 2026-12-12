package com.taskboard.backend.board;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BoardColumnService {

    /** Hard limit from specs/board.md. */
    static final int MAX_COLUMNS = 8;

    private final BoardRepository boardRepository;
    private final BoardColumnRepository columnRepository;
    private final CardService cardService;

    public BoardColumnService(
            BoardRepository boardRepository, BoardColumnRepository columnRepository, CardService cardService) {
        this.boardRepository = boardRepository;
        this.columnRepository = columnRepository;
        this.cardService = cardService;
    }

    @Transactional(readOnly = true)
    public List<BoardColumn> list(UUID boardId) {
        requireBoard(boardId);
        return columnRepository.findByBoardIdOrderByPositionAsc(boardId);
    }

    @Transactional
    public BoardColumn create(UUID boardId, String name) {
        // Locks the board row so concurrent creates cannot both pass the limit check.
        boardRepository.findByIdForUpdate(boardId).orElseThrow(() -> new BoardNotFoundException(boardId));
        long count = columnRepository.countByBoardId(boardId);
        if (count >= MAX_COLUMNS) {
            throw new IllegalArgumentException("A board can have at most " + MAX_COLUMNS + " columns");
        }
        return columnRepository.save(new BoardColumn(boardId, validateName(name), (int) count));
    }

    @Transactional
    public BoardColumn rename(UUID boardId, UUID columnId, String name) {
        BoardColumn column = requireColumn(boardId, columnId);
        column.rename(validateName(name));
        return column;
    }

    @Transactional
    public void delete(UUID boardId, UUID columnId) {
        BoardColumn column = requireColumn(boardId, columnId);
        columnRepository.delete(column);
        columnRepository.flush();
        // The DB cascade removes the column's card placements; card content that lost its last
        // placement is deleted too (v1 behaviour), while cards still placed on other boards survive.
        cardService.deleteUnplacedCards();
        List<BoardColumn> remaining = columnRepository.findByBoardIdOrderByPositionAsc(boardId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setPosition(i);
        }
    }

    private void requireBoard(UUID boardId) {
        if (!boardRepository.existsById(boardId)) {
            throw new BoardNotFoundException(boardId);
        }
    }

    private BoardColumn requireColumn(UUID boardId, UUID columnId) {
        return columnRepository
                .findByIdAndBoardId(columnId, boardId)
                .orElseThrow(() -> new BoardColumnNotFoundException(columnId));
    }

    private String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Column name must not be blank");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("Column name must be at most 255 characters");
        }
        return trimmed;
    }
}
