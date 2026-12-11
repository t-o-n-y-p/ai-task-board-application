package com.taskboard.backend.board;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.taskboard.backend.board.CardService.CardView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Covers the synchronization conditions from specs/board.md («Синхронизация»):
 *
 * <ul>
 *   <li>simultaneous movement of the same card, or of two different cards, must not make cards
 *       disappear or duplicate;</li>
 *   <li>simultaneous change of a card's content and its position within the column must keep all
 *       changes;</li>
 *   <li>after a connection interruption the board must reflect the actual state once the
 *       connection is restored (the client refetches the authoritative state and sees every
 *       change that landed while it was offline).</li>
 * </ul>
 *
 * The tests run against a real PostgreSQL started with Testcontainers (specs/technical.md
 * forbids in-memory databases), so the concurrency behaviour reflects real database locking and
 * transaction visibility.
 */
@SpringBootTest
@Testcontainers
class BoardSyncTest {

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
    void simultaneousMovesOfTheSameCardDoNotMakeItDisappearOrDuplicate() throws Exception {
        UUID boardId = boardService.create("Доска A").getId();
        UUID columnOne = columnService.create(boardId, "Колонка 1").getId();
        UUID columnTwo = columnService.create(boardId, "Колонка 2").getId();
        UUID columnThree = columnService.create(boardId, "Колонка 3").getId();
        List<CardView> cards = createCards(boardId, columnOne, 6);
        UUID movedCardId = cards.get(0).id();

        // Two clients move the very same card to different columns at (almost) the same moment.
        runConcurrently(
                () -> cardService.move(boardId, movedCardId, columnTwo, 0),
                () -> cardService.move(boardId, movedCardId, columnThree, 1));

        // The card exists exactly once, on the board, in one of the two target columns.
        assertBoardConsistent(boardId, cardIds(cards));
        CardView moved = findCard(boardId, movedCardId);
        assertTrue(
                moved.columnId().equals(columnTwo) || moved.columnId().equals(columnThree),
                "The moved card must end up in one of the target columns");
    }

    @Test
    void simultaneousMovesOfTwoDifferentCardsDoNotMakeAnyCardDisappearOrDuplicate() throws Exception {
        UUID boardId = boardService.create("Доска B").getId();
        UUID columnOne = columnService.create(boardId, "Колонка 1").getId();
        UUID columnTwo = columnService.create(boardId, "Колонка 2").getId();
        List<CardView> cards = createCards(boardId, columnOne, 6);

        // Two clients move two different cards into the same column at the same moment.
        runConcurrently(
                () -> cardService.move(boardId, cards.get(0).id(), columnTwo, 0),
                () -> cardService.move(boardId, cards.get(1).id(), columnTwo, 1));

        // No card disappeared or duplicated; both moved cards sit in the target column.
        assertBoardConsistent(boardId, cardIds(cards));
        List<CardView> inColumnTwo = columnCards(boardId, columnTwo);
        assertEquals(2, inColumnTwo.size());
        assertEquals(
                Set.of(cards.get(0).id(), cards.get(1).id()),
                inColumnTwo.stream().map(CardView::id).collect(Collectors.toSet()));
    }

    @Test
    void simultaneousContentEditAndPositionChangeOfACardBothSurvive() throws Exception {
        UUID boardId = boardService.create("Доска C").getId();
        UUID columnOne = columnService.create(boardId, "Колонка 1").getId();
        UUID columnTwo = columnService.create(boardId, "Колонка 2").getId();
        List<CardView> cards = createCards(boardId, columnOne, 3);
        UUID editedCardId = cards.get(1).id();

        // One client edits the card's content while another moves it within the same column.
        runConcurrently(
                () -> cardService.update(
                        boardId, editedCardId, "Новое название", "Новое описание", null, List.of("срочно", "баг")),
                () -> cardService.move(boardId, editedCardId, columnOne, 2));

        assertBoardConsistent(boardId, cardIds(cards));
        CardView result = findCard(boardId, editedCardId);
        assertEquals("Новое название", result.name());
        assertEquals("Новое описание", result.description());
        assertEquals(Set.of("срочно", "баг"), Set.copyOf(result.labels()));
        assertEquals(columnOne, result.columnId());
        assertEquals(2, result.position());
    }

    @Test
    void afterInterruptionTheRefetchedBoardReflectsTheActualState() throws Exception {
        UUID boardId = boardService.create("Доска D").getId();
        UUID columnOne = columnService.create(boardId, "Колонка 1").getId();
        UUID columnTwo = columnService.create(boardId, "Колонка 2").getId();
        List<CardView> cards = createCards(boardId, columnOne, 4);

        // The client loads the board and then its connection drops: it will miss every update.
        List<CardView> staleSnapshot = cardService.listByBoard(boardId);

        // Other users keep working while this client is offline: one edits a card's content,
        // another moves a card, and a third creates a new one.
        runConcurrently(
                () -> cardService.update(
                        boardId, cards.get(0).id(), "Изменённая карточка", "Описание", null, List.of("важно")),
                () -> cardService.move(boardId, cards.get(1).id(), columnTwo, 0));
        CardView newCard = cardService.create(boardId, columnTwo, "Новая карточка", null, null, null);

        // After the connection is restored the client refetches the authoritative state
        // (the frontend does exactly this on 'cards-changed' / reconnect) and must see it all.
        List<CardView> current = cardService.listByBoard(boardId);
        List<UUID> expectedIds = new ArrayList<>(cardIds(cards));
        expectedIds.add(newCard.id());
        assertBoardConsistent(boardId, expectedIds);

        CardView edited = findCard(current, cards.get(0).id());
        assertEquals("Изменённая карточка", edited.name());
        assertEquals(List.of("важно"), edited.labels());
        CardView moved = findCard(current, cards.get(1).id());
        assertEquals(columnTwo, moved.columnId());
        assertEquals(0, moved.position());
        CardView created = findCard(current, newCard.id());
        assertEquals(columnTwo, created.columnId());
        assertEquals(1, created.position());

        // The stale snapshot proves the changes really happened after the client went offline.
        assertEquals("Карточка 0", findCard(staleSnapshot, cards.get(0).id()).name());
        assertTrue(staleSnapshot.stream().noneMatch(card -> card.id().equals(newCard.id())));
        assertNotEquals(staleSnapshot, current);
    }

    // --- Helpers ---

    private List<CardView> createCards(UUID boardId, UUID columnId, int count) {
        List<CardView> cards = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            cards.add(cardService.create(boardId, columnId, "Карточка " + i, null, null, null));
        }
        return cards;
    }

    private List<UUID> cardIds(List<CardView> cards) {
        return cards.stream().map(CardView::id).toList();
    }

    private CardView findCard(UUID boardId, UUID cardId) {
        return cardService.listByBoard(boardId).stream()
                .filter(card -> card.id().equals(cardId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Card not found on the board: " + cardId));
    }

    private CardView findCard(List<CardView> cards, UUID cardId) {
        return cards.stream()
                .filter(card -> card.id().equals(cardId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Card not found in the snapshot: " + cardId));
    }

    private List<CardView> columnCards(UUID boardId, UUID columnId) {
        return cardService.listByColumn(boardId, columnId);
    }

    /**
     * Asserts the board state the client would render after a refetch: every expected card is
     * present exactly once (nothing disappeared or duplicated) and the positions inside each
     * column are contiguous 0..n-1.
     */
    private void assertBoardConsistent(UUID boardId, List<UUID> expectedCardIds) {
        List<CardView> cards = cardService.listByBoard(boardId);
        Set<UUID> seen = new HashSet<>();
        for (CardView card : cards) {
            assertTrue(seen.add(card.id()), "Card duplicated on the board: " + card.id());
        }
        assertEquals(Set.copyOf(expectedCardIds), seen, "Board must contain exactly the expected cards");

        Map<UUID, List<CardView>> byColumn = cards.stream().collect(Collectors.groupingBy(CardView::columnId));
        for (Map.Entry<UUID, List<CardView>> entry : byColumn.entrySet()) {
            List<Integer> positions =
                    entry.getValue().stream().map(CardView::position).sorted().toList();
            for (int i = 0; i < positions.size(); i++) {
                assertEquals(i, positions.get(i), "Positions in column " + entry.getKey() + " must be contiguous");
            }
        }
    }

    /** Runs both actions on separate threads, released at (almost) the same moment. */
    private void runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ConcurrentLinkedQueue<Exception> failures = new ConcurrentLinkedQueue<>();
        try {
            for (Runnable action : List.of(first, second)) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        action.run();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (Exception e) {
                        failures.add(e);
                    }
                });
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "Worker threads did not start in time");
            start.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS), "Concurrent operations did not finish in time");
        } finally {
            pool.shutdownNow();
        }
        if (!failures.isEmpty()) {
            throw new AssertionError("Concurrent operations failed", failures.peek());
        }
    }
}
