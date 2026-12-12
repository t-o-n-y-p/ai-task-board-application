package com.taskboard.backend.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.taskboard.backend.board.CardService.CardView;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Covers the 2-board placement cap from specs/entities.md and specs/board.md («Карточка на
 * нескольких досках»): a card can be attached to a second board, {@code boardCount} in the card
 * read-model reflects how many boards host the card (the UI hides the attach button at the cap),
 * and attaching beyond the cap or to a board the card is already on is rejected.
 *
 * <p>Runs against a real PostgreSQL started with Testcontainers (specs/technical.md forbids
 * in-memory databases), same setup as {@link BoardSyncTest}.
 */
@SpringBootTest
@Testcontainers
class CardPlacementTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private BoardService boardService;

    @Autowired
    private BoardColumnService columnService;

    @Autowired
    private CardService cardService;

    @Test
    void cardCanBeAttachedToASecondBoardAndBoardCountReflectsIt() {
        UUID boardOne = boardService.create("Board 1").getId();
        UUID columnOne = columnService.create(boardOne, "Column").getId();
        UUID cardId = cardService
                .create(boardOne, columnOne, "Card", null, null, List.of())
                .id();
        assertEquals(1, findCard(boardOne, cardId).boardCount());

        UUID boardTwo = boardService.create("Board 2").getId();
        UUID columnTwo = columnService.create(boardTwo, "Column").getId();
        cardService.place(boardOne, cardId, boardTwo, columnTwo);

        // The cap is visible from both boards: each client refetches and learns boardCount = 2.
        assertEquals(2, findCard(boardOne, cardId).boardCount());
        assertEquals(2, findCard(boardTwo, cardId).boardCount());
    }

    @Test
    void cardAlreadyOnTwoBoardsCannotBeAttachedToAThirdBoard() {
        UUID boardOne = boardService.create("Board 1").getId();
        UUID boardTwo = boardService.create("Board 2").getId();
        UUID boardThree = boardService.create("Board 3").getId();
        UUID columnOne = columnService.create(boardOne, "Column").getId();
        UUID columnTwo = columnService.create(boardTwo, "Column").getId();
        UUID columnThree = columnService.create(boardThree, "Column").getId();
        UUID cardId = cardService
                .create(boardOne, columnOne, "Card", null, null, List.of())
                .id();

        cardService.place(boardOne, cardId, boardTwo, columnTwo);

        // The cap is enforced server-side, not just hidden in the UI.
        assertThrows(
                IllegalArgumentException.class, () -> cardService.place(boardOne, cardId, boardThree, columnThree));
        // Re-attaching to a board the card is already on stays rejected as well.
        assertThrows(IllegalArgumentException.class, () -> cardService.place(boardOne, cardId, boardTwo, columnTwo));
        assertEquals(2, findCard(boardOne, cardId).boardCount());
    }

    private CardView findCard(UUID boardId, UUID cardId) {
        return cardService.listByBoard(boardId).stream()
                .filter(card -> card.id().equals(cardId))
                .findFirst()
                .orElseThrow();
    }
}
