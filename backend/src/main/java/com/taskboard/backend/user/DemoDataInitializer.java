package com.taskboard.backend.user;

import com.taskboard.backend.board.Board;
import com.taskboard.backend.board.BoardColumn;
import com.taskboard.backend.board.BoardColumnRepository;
import com.taskboard.backend.board.BoardRepository;
import com.taskboard.backend.board.Card;
import com.taskboard.backend.board.CardLabel;
import com.taskboard.backend.board.CardLabelRepository;
import com.taskboard.backend.board.CardPlacement;
import com.taskboard.backend.board.CardPlacementRepository;
import com.taskboard.backend.board.CardRepository;
import com.taskboard.backend.board.Label;
import com.taskboard.backend.board.LabelRepository;
import com.taskboard.backend.config.DemoDataProperties;
import com.taskboard.backend.config.DemoDataStateRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds demo data on the first start of the application: 2 users, 2 boards, 20 cards.
 *
 * <p>Whether the demo data was seeded is recorded in the {@code demo_data_state} table (see
 * {@code V5__demo_data_marker.sql}) and the marker is written in the same transaction as the data
 * itself, so the seed happens exactly once and is safe against concurrent backends.
 *
 * <p>The previous "the database must be empty" check was wrong: per specs/login.md a user is
 * created automatically on the first login, so logging in before the backend finished seeding left
 * a single row in {@code users} and the demo data was never seeded, leaving the boards page empty.
 *
 * <p>Existing databases keep their contents: the demo data is only added when the marker is
 * missing, and the demo users are created only if no user with their name exists yet. Passwords
 * are stored only as BCrypt hashes and are supplied through the environment
 * (see specs/technical.md).
 */
@Component
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private static final String ALICE = "alice";

    private static final String BOB = "bob";

    private final UserRepository userRepository;

    private final BoardRepository boardRepository;

    private final BoardColumnRepository columnRepository;

    private final CardRepository cardRepository;

    private final CardPlacementRepository placementRepository;

    private final LabelRepository labelRepository;

    private final CardLabelRepository cardLabelRepository;

    private final PasswordEncoder passwordEncoder;

    private final DemoDataProperties properties;

    private final DemoDataStateRepository demoDataStateRepository;

    public DemoDataInitializer(
            UserRepository userRepository,
            BoardRepository boardRepository,
            BoardColumnRepository columnRepository,
            CardRepository cardRepository,
            CardPlacementRepository placementRepository,
            LabelRepository labelRepository,
            CardLabelRepository cardLabelRepository,
            PasswordEncoder passwordEncoder,
            DemoDataProperties properties,
            DemoDataStateRepository demoDataStateRepository) {
        this.userRepository = userRepository;
        this.boardRepository = boardRepository;
        this.columnRepository = columnRepository;
        this.cardRepository = cardRepository;
        this.placementRepository = placementRepository;
        this.labelRepository = labelRepository;
        this.cardLabelRepository = cardLabelRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.demoDataStateRepository = demoDataStateRepository;
    }

    /** A demo card: column key, name, description, assignee name (nullable), labels. */
    private record DemoCard(String columnKey, String name, String description, String assignee, List<String> labels) {}

    /** A demo column: the board it belongs to and its id. */
    private record DemoColumn(UUID boardId, UUID columnId) {}

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }
        // Atomically claims the seeding: only the backend whose INSERT actually inserted the marker
        // row proceeds, so a second instance (or a later start) never seeds twice.
        if (demoDataStateRepository.claimIfAbsent() == 0) {
            log.debug("Demo data is skipped: it has already been seeded.");
            return;
        }
        seed();
        log.info(
                "Demo data created: {} users, {} boards, {} cards.",
                userRepository.count(),
                boardRepository.count(),
                cardRepository.count());
    }

    private void seed() {
        Map<String, UUID> userIds = new LinkedHashMap<>();
        userIds.put(ALICE, findOrCreateUser(ALICE, properties.alicePassword()));
        userIds.put(BOB, findOrCreateUser(BOB, properties.bobPassword()));

        UUID productBoard = createBoard("Product backlog");
        UUID personalBoard = createBoard("Personal");

        Map<String, DemoColumn> columns = new LinkedHashMap<>();
        columns.put("product.backlog", new DemoColumn(productBoard, createColumn(productBoard, "Backlog", 0)));
        columns.put("product.inProgress", new DemoColumn(productBoard, createColumn(productBoard, "In progress", 1)));
        columns.put("product.done", new DemoColumn(productBoard, createColumn(productBoard, "Done", 2)));
        columns.put("personal.ideas", new DemoColumn(personalBoard, createColumn(personalBoard, "Ideas", 0)));
        columns.put("personal.today", new DemoColumn(personalBoard, createColumn(personalBoard, "Today", 1)));
        columns.put("personal.later", new DemoColumn(personalBoard, createColumn(personalBoard, "Later", 2)));

        Map<String, UUID> labelIds = new LinkedHashMap<>();
        for (String name : List.of("bug", "feature", "urgent", "design", "backend", "frontend", "docs")) {
            labelIds.put(name, findOrCreateLabel(name));
        }

        Map<String, Integer> positions = new LinkedHashMap<>();
        for (DemoCard demoCard : demoCards()) {
            createCard(demoCard, columns.get(demoCard.columnKey()), userIds, labelIds, positions);
        }
    }

    /**
     * Returns the demo user, creating it only if no user with that name exists yet. A user may
     * already be present because specs/login.md registers users automatically on the first login,
     * in which case the existing account (and its password) is kept untouched.
     */
    private UUID findOrCreateUser(String name, String password) {
        return userRepository
                .findByName(name)
                .map(User::getId)
                .orElseGet(() -> userRepository
                        .saveAndFlush(new User(name, passwordEncoder.encode(password)))
                        .getId());
    }

    private UUID createBoard(String name) {
        return boardRepository.saveAndFlush(new Board(name)).getId();
    }

    private UUID createColumn(UUID boardId, String name, int position) {
        return columnRepository
                .saveAndFlush(new BoardColumn(boardId, name, position))
                .getId();
    }

    /** Labels are global and unique, so a label with the same name is reused instead of duplicated. */
    private UUID findOrCreateLabel(String name) {
        return labelRepository
                .findByName(name)
                .map(Label::getId)
                .orElseGet(() -> labelRepository.saveAndFlush(new Label(name)).getId());
    }

    private void createCard(
            DemoCard demoCard,
            DemoColumn column,
            Map<String, UUID> userIds,
            Map<String, UUID> labelIds,
            Map<String, Integer> positions) {
        // Positions are contiguous and zero-based inside every column
        int position = positions.merge(column.columnId().toString(), 0, Integer::sum);
        Card card = cardRepository.saveAndFlush(new Card(
                demoCard.name(),
                demoCard.description(),
                demoCard.assignee() == null ? null : userIds.get(demoCard.assignee())));
        placementRepository.saveAndFlush(
                new CardPlacement(card.getId(), column.boardId(), column.columnId(), position));
        positions.put(column.columnId().toString(), position + 1);

        List<CardLabel> links = new ArrayList<>();
        for (String labelName : demoCard.labels()) {
            links.add(new CardLabel(card.getId(), labelIds.get(labelName)));
        }
        cardLabelRepository.saveAll(links);
        cardLabelRepository.flush();
    }

    /** 10 cards on the product board and 10 cards on the personal board. */
    private List<DemoCard> demoCards() {
        return List.of(
                new DemoCard(
                        "product.backlog",
                        "Set up continuous deployment",
                        "Publish the boot jars and deploy on merge to main.",
                        "alice",
                        List.of("backend", "feature")),
                new DemoCard(
                        "product.backlog",
                        "Add dark mode",
                        "Respect the prefers-color-scheme media query on all pages.",
                        "bob",
                        List.of("design", "frontend")),
                new DemoCard(
                        "product.backlog",
                        "Rate limit the login endpoint",
                        "Protect the endpoint from brute force attempts.",
                        "alice",
                        List.of("urgent", "backend")),
                new DemoCard(
                        "product.backlog",
                        "Write the API documentation",
                        "Describe every endpoint of the backend API.",
                        "bob",
                        List.of("docs")),
                new DemoCard(
                        "product.backlog",
                        "Paginate the board list",
                        "Ten boards per page with a stable order.",
                        null,
                        List.of("frontend")),
                new DemoCard(
                        "product.inProgress",
                        "Fix duplicated cards after a drag and drop",
                        "Cards may appear twice when two users move cards at the same time.",
                        "bob",
                        List.of("bug", "urgent")),
                new DemoCard(
                        "product.inProgress",
                        "Show the \"+N\" pseudo label",
                        "Cards with more than five labels must show a \"+N\" counter.",
                        "alice",
                        List.of("frontend")),
                new DemoCard(
                        "product.inProgress",
                        "Reconnect the event stream after a backend restart",
                        "The SSE stream must be re-established automatically.",
                        "bob",
                        List.of("bug", "backend")),
                new DemoCard(
                        "product.done",
                        "Create the database migrations",
                        "Flyway migrations for boards, columns, cards, labels and users.",
                        "alice",
                        List.of("backend", "docs")),
                new DemoCard(
                        "product.done",
                        "Add login and logout",
                        "Session based authentication stored in PostgreSQL.",
                        "bob",
                        List.of("backend")),
                new DemoCard(
                        "personal.ideas",
                        "Learn the guitar",
                        "Ten minutes of practice every evening.",
                        "alice",
                        List.of("design")),
                new DemoCard(
                        "personal.ideas",
                        "Plan a trip to Norway",
                        "Look at the fjords and the coastal hiking trails.",
                        "alice",
                        List.of("docs")),
                new DemoCard(
                        "personal.ideas",
                        "Read Designing Data-Intensive Applications",
                        "Especially the chapters about consistency.",
                        "bob",
                        List.of("docs")),
                new DemoCard(
                        "personal.today",
                        "Buy groceries",
                        "Milk, coffee, bread and vegetables.",
                        "bob",
                        List.of("urgent")),
                new DemoCard("personal.today", "Pay the electricity bill", null, "alice", List.of("urgent")),
                new DemoCard(
                        "personal.today",
                        "Fix the leaking faucet",
                        "The washer needs to be replaced.",
                        "alice",
                        List.of("bug")),
                new DemoCard(
                        "personal.today",
                        "Renew the gym membership",
                        "Call the club or use its mobile app.",
                        "bob",
                        List.of("feature")),
                new DemoCard(
                        "personal.later",
                        "Repaint the balcony",
                        "Choose a weather resistant light grey.",
                        "bob",
                        List.of("design")),
                new DemoCard(
                        "personal.later",
                        "Organize the photo archive",
                        "Group the pictures by year and by place.",
                        "alice",
                        List.of("docs")),
                new DemoCard(
                        "personal.later",
                        "Replace the winter tires",
                        "Book an appointment before the first frost.",
                        "alice",
                        List.of("backend")));
    }

    /** Exposes the demo user names for the README and for tests. */
    public static List<String> demoUserNames() {
        return List.of(ALICE, BOB);
    }
}
