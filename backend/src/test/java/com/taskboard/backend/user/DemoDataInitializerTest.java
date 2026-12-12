package com.taskboard.backend.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.taskboard.backend.board.Board;
import com.taskboard.backend.board.BoardColumn;
import com.taskboard.backend.board.BoardColumnRepository;
import com.taskboard.backend.board.BoardRepository;
import com.taskboard.backend.board.Card;
import com.taskboard.backend.board.CardPlacement;
import com.taskboard.backend.board.CardPlacementRepository;
import com.taskboard.backend.board.CardRepository;
import com.taskboard.backend.config.DemoDataStateRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Verifies the demo data that is seeded on the first start of the application: 2 users, 2 boards
 * and 20 cards, with contiguous positions and hashed passwords.
 *
 * <p>Runs against a real PostgreSQL started with Testcontainers (specs/technical.md forbids
 * in-memory databases), exactly like the rest of the backend tests.
 */
@SpringBootTest
@Testcontainers
class DemoDataInitializerTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private BoardColumnRepository columnRepository;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private CardPlacementRepository placementRepository;

    @Autowired
    private DemoDataStateRepository demoDataStateRepository;

    @Autowired
    private DemoDataInitializer demoDataInitializer;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsTwoUsersTwoBoardsAndTwentyCardsOnAnEmptyDatabase() {
        assertEquals(2, userRepository.count(), "Demo data must contain exactly two users");
        assertEquals(2, boardRepository.count(), "Demo data must contain exactly two boards");
        assertEquals(20, cardRepository.count(), "Demo data must contain exactly twenty cards");

        Set<String> userNames =
                userRepository.findAll().stream().map(User::getName).collect(Collectors.toSet());
        assertEquals(Set.of("alice", "bob"), userNames);
        for (String name : DemoDataInitializer.demoUserNames()) {
            assertNotNull(userRepository.findByName(name).orElse(null), "Demo user must exist: " + name);
        }

        List<Board> boards = boardRepository.findAll();
        assertEquals(2, boards.stream().map(Board::getName).distinct().count(), "Board names must differ");
        assertEquals(6, columnRepository.count(), "Each demo board has three columns");
        for (Board board : boards) {
            List<BoardColumn> columns = columnRepository.findByBoardIdOrderByPositionAsc(board.getId());
            assertEquals(3, columns.size(), "Each demo board has three columns: " + board.getName());
            for (int i = 0; i < columns.size(); i++) {
                assertEquals(i, columns.get(i).getPosition(), "Column positions must be contiguous");
            }
        }

        // Every card sits in a column of a demo board via its placement, with a contiguous
        // zero-based position inside its column (specs/entities.md)
        Set<UUID> boardIds = boards.stream().map(Board::getId).collect(Collectors.toSet());
        Set<UUID> demoUserIds =
                userRepository.findAll().stream().map(User::getId).collect(Collectors.toSet());
        Set<UUID> seenColumnIds = new HashSet<>();
        int withAssignee = 0;
        for (BoardColumn column : columnRepository.findAll()) {
            assertTrue(boardIds.contains(column.getBoardId()), "Column must belong to a demo board");
            List<CardPlacement> placements = placementRepository.findByColumnIdOrderByPositionAsc(column.getId());
            List<Integer> positions =
                    placements.stream().map(CardPlacement::getPosition).sorted().toList();
            for (int i = 0; i < positions.size(); i++) {
                assertEquals(i, positions.get(i), "Positions in column " + column.getName() + " must be contiguous");
            }
            for (CardPlacement placement : placements) {
                Card card = cardRepository.findById(placement.getCardId()).orElseThrow();
                assertEquals(column.getBoardId(), placement.getBoardId(), "Placement must point to the column's board");
                assertNotNull(card.getName());
                seenColumnIds.add(column.getId());
                if (card.getAssigneeId() != null) {
                    withAssignee++;
                    assertTrue(demoUserIds.contains(card.getAssigneeId()), "Assignee must be a demo user");
                }
            }
        }
        assertEquals(6, seenColumnIds.size(), "All demo columns must hold cards");
        assertTrue(withAssignee > 0, "Demo cards must have assignees");
    }

    @Test
    void demoPasswordsAreStoredAsBcryptHashesAndMatchTheDocumentedOnes() {
        for (User user : userRepository.findAll()) {
            assertTrue(
                    user.getPasswordHash().startsWith("$2"),
                    "Passwords must be stored only as BCrypt hashes (specs/entities.md)");
            assertTrue(
                    passwordEncoder.matches("demo1234", user.getPasswordHash()),
                    "The demo password documented in README.md must work for " + user.getName());
        }
    }

    /**
     * Regression test for the empty boards page reported after a fresh start.
     *
     * <p>Per specs/login.md a user is created automatically on the first login, so a user who logs
     * in before the backend finishes seeding used to leave a single row in {@code users}. The
     * previous "the database must be empty" check then skipped the demo data for good and the
     * boards page stayed empty. The seeding is now decided by the demo-data marker instead.
     */
    @Test
    void seedsDemoDataEvenWhenAUserWasRegisteredByTheFirstLogin() throws Exception {
        // Simulate the reported scenario on a database that already contains a real user and no
        // boards: the demo data must still be seeded and the existing user must keep its password.
        demoDataStateRepository.deleteAll();
        cardRepository.deleteAll();
        columnRepository.deleteAll();
        boardRepository.deleteAll();
        userRepository.deleteAll();
        User existing = new User("carol", passwordEncoder.encode("carolspass"));
        userRepository.saveAndFlush(existing);

        demoDataInitializer.run(new EmptyApplicationArguments());

        assertEquals(3, userRepository.count(), "The demo users are added next to the existing one");
        assertEquals(2, boardRepository.count(), "Demo boards must be seeded even with existing users");
        assertEquals(20, cardRepository.count());

        User untouched = userRepository.findByName("carol").orElseThrow();
        assertTrue(
                passwordEncoder.matches("carolspass", untouched.getPasswordHash()),
                "The password of a user registered through the login flow must not be changed");

        // Seeding is idempotent: a second run (for example after a restart) adds nothing.
        demoDataInitializer.run(new EmptyApplicationArguments());
        assertEquals(3, userRepository.count(), "Restarting must not duplicate the demo users");
        assertEquals(2, boardRepository.count(), "Restarting must not duplicate the demo boards");
        assertEquals(20, cardRepository.count(), "Restarting must not duplicate the demo cards");
    }

    /** Empty {@link ApplicationArguments} for invoking the initializer directly. */
    private static final class EmptyApplicationArguments extends DefaultApplicationArguments {

        EmptyApplicationArguments() {
            super(new String[0]);
        }
    }
}
