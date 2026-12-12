package com.taskboard.backend.board;

import com.taskboard.backend.user.User;
import com.taskboard.backend.user.UserRepository;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Card operations. A card's content is stored on the card itself while each board it is shown on
 * has its own {@link CardPlacement} (column + position), so a card can live on several boards, at
 * most {@value #MAX_BOARDS_PER_CARD} of them (specs/entities.md). All operations stay board-scoped:
 * they act on the placement of the card on the given board and never affect its placements on
 * other boards.
 */
@Service
public class CardService {

    /** Hard limit from specs/entities.md: a card may be placed on at most 2 boards. */
    static final int MAX_BOARDS_PER_CARD = 2;

    private final CardRepository cardRepository;
    private final CardPlacementRepository placementRepository;
    private final CardLabelRepository cardLabelRepository;
    private final LabelRepository labelRepository;
    private final BoardColumnRepository columnRepository;
    private final BoardRepository boardRepository;
    private final UserRepository userRepository;
    private final LabelService labelService;

    public CardService(
            CardRepository cardRepository,
            CardPlacementRepository placementRepository,
            CardLabelRepository cardLabelRepository,
            LabelRepository labelRepository,
            BoardColumnRepository columnRepository,
            BoardRepository boardRepository,
            UserRepository userRepository,
            LabelService labelService) {
        this.cardRepository = cardRepository;
        this.placementRepository = placementRepository;
        this.cardLabelRepository = cardLabelRepository;
        this.labelRepository = labelRepository;
        this.columnRepository = columnRepository;
        this.boardRepository = boardRepository;
        this.userRepository = userRepository;
        this.labelService = labelService;
    }

    /** Rich read-model for a card, including resolved assignee name and label names. */
    public record CardView(
            UUID id,
            UUID columnId,
            String name,
            String description,
            UUID assigneeId,
            String assigneeName,
            List<String> labels,
            int position,
            /** How many boards the card is placed on (specs/board.md: the attach button shows
             * only while this is below {@code MAX_BOARDS_PER_CARD}). */
            int boardCount) {}

    /**
     * Lists all cards for every column of the given board. Returns a flat list; the client groups
     * them by columnId.
     */
    @Transactional(readOnly = true)
    public List<CardView> listByBoard(UUID boardId) {
        List<BoardColumn> columns = columnRepository.findByBoardIdOrderByPositionAsc(boardId);
        Map<UUID, Integer> columnOrder = new HashMap<>();
        for (int i = 0; i < columns.size(); i++) {
            columnOrder.put(columns.get(i).getId(), i);
        }
        List<CardPlacement> placements = placementRepository.findByBoardId(boardId).stream()
                .filter(placement -> columnOrder.containsKey(placement.getColumnId()))
                .sorted(Comparator.comparingInt((CardPlacement p) -> columnOrder.get(p.getColumnId()))
                        .thenComparingInt(CardPlacement::getPosition))
                .toList();
        return buildViews(placements);
    }

    @Transactional(readOnly = true)
    public List<CardView> listByColumn(UUID boardId, UUID columnId) {
        requireColumn(boardId, columnId);
        return buildViews(placementRepository.findByColumnIdOrderByPositionAsc(columnId));
    }

    /**
     * Creates a card in the given column of the board. Resolves the assignee by name (optional)
     * and creates or reuses labels by name. The card is appended at the end of the column.
     */
    @Transactional
    public CardView create(
            UUID boardId,
            UUID columnId,
            String name,
            String description,
            String assigneeName,
            List<String> labelNames) {
        requireColumn(boardId, columnId);
        String cardName = validateName(name);
        long count = placementRepository.countByColumnId(columnId);
        Card card = cardRepository.save(
                new Card(cardName, normalizeDescription(description), resolveAssigneeId(assigneeName)));
        CardPlacement placement =
                placementRepository.save(new CardPlacement(card.getId(), boardId, columnId, (int) count));

        if (labelNames != null && !labelNames.isEmpty()) {
            for (String labelName : labelNames) {
                Label label = labelService.findOrCreate(labelName);
                cardLabelRepository.save(new CardLabel(card.getId(), label.getId()));
            }
        }
        return buildViews(List.of(placement)).get(0);
    }

    /**
     * Updates the card's name, description and assignee. When labelNames is not null the card's
     * labels are replaced with the given ones (find-or-create by name); null keeps them unchanged.
     * The change concerns the shared card content, so it applies to every board the card is placed
     * on (specs/board.md «Карточка на нескольких досках»).
     */
    @Transactional
    public CardView update(
            UUID boardId, UUID cardId, String name, String description, String assigneeName, List<String> labelNames) {
        lockBoard(boardId);
        CardPlacement placement = requirePlacementInBoard(boardId, cardId);
        Card card = requireCard(placement.getCardId());
        card.update(validateName(name), normalizeDescription(description), resolveAssigneeId(assigneeName));
        if (labelNames != null) {
            cardLabelRepository.deleteByCardId(cardId);
            cardLabelRepository.flush();
            for (String labelName : labelNames) {
                Label label = labelService.findOrCreate(labelName);
                cardLabelRepository.save(new CardLabel(cardId, label.getId()));
            }
        }
        return buildViews(List.of(placement)).get(0);
    }

    /**
     * Moves the card to the given position of the target column on this board. Positions of both
     * the source and the target column are re-indexed so they stay contiguous (specs/board.md).
     * Placements of the card on other boards are not touched.
     */
    @Transactional
    public CardView move(UUID boardId, UUID cardId, UUID targetColumnId, int position) {
        lockBoard(boardId);
        CardPlacement placement = requirePlacementInBoard(boardId, cardId);
        BoardColumn targetColumn = requireColumn(boardId, targetColumnId);
        List<CardPlacement> source = placementRepository.findByColumnIdOrderByPositionAsc(placement.getColumnId());
        List<CardPlacement> target = placementRepository.findByColumnIdOrderByPositionAsc(targetColumnId);
        source.removeIf(p -> p.getCardId().equals(cardId));
        // No-op for cross-column moves; removes the card from its old slot for in-column moves.
        target.removeIf(p -> p.getCardId().equals(cardId));
        reindex(source);
        int index = Math.max(0, Math.min(position, target.size()));
        placement.moveTo(targetColumn.getId(), index);
        target.add(index, placement);
        reindex(target);
        return buildViews(List.of(placement)).get(0);
    }

    /**
     * Attaches the card — which must be placed on the source board — to another board: creates a
     * placement at the end of the given column of the target board (specs/board.md «Карточка на
     * нескольких досках»). The content stays shared, so the card immediately shows up on the target
     * board. A card already placed on {@value #MAX_BOARDS_PER_CARD} boards cannot be attached
     * anywhere else (specs/entities.md).
     */
    @Transactional
    public CardView place(UUID sourceBoardId, UUID cardId, UUID targetBoardId, UUID targetColumnId) {
        requirePlacementInBoard(sourceBoardId, cardId);
        // Also validates that the target board exists and serializes appends of placements to it.
        lockBoard(targetBoardId);
        if (placementRepository.findByCardIdAndBoardId(cardId, targetBoardId).isPresent()) {
            // Includes the "current board cannot be picked" case: the card is already placed there.
            throw new IllegalArgumentException("Card is already placed on board " + targetBoardId);
        }
        if (placementRepository.countByCardId(cardId) >= MAX_BOARDS_PER_CARD) {
            throw new IllegalArgumentException("A card can be placed on at most " + MAX_BOARDS_PER_CARD + " boards");
        }
        BoardColumn targetColumn = requireColumn(targetBoardId, targetColumnId);
        long count = placementRepository.countByColumnId(targetColumn.getId());
        CardPlacement placement =
                placementRepository.save(new CardPlacement(cardId, targetBoardId, targetColumn.getId(), (int) count));
        return buildViews(List.of(placement)).get(0);
    }

    /** All boards the card is currently placed on. */
    @Transactional(readOnly = true)
    public List<UUID> placedBoardIds(UUID cardId) {
        return placementRepository.findByCardId(cardId).stream()
                .map(CardPlacement::getBoardId)
                .toList();
    }

    /**
     * Removes the card from this board and re-indexes the remaining cards of its column so their
     * positions stay contiguous (specs/board.md). The shared card content is deleted only when the
     * card is no longer placed on any board; label links are removed explicitly and by the DB
     * cascade. Returns the ids of all boards the card was placed on (including this one) so the
     * caller can notify their clients (specs/board.md «Карточка на нескольких досках»).
     */
    @Transactional
    public List<UUID> delete(UUID boardId, UUID cardId) {
        lockBoard(boardId);
        CardPlacement placement = requirePlacementInBoard(boardId, cardId);
        UUID columnId = placement.getColumnId();
        List<UUID> affectedBoards = placedBoardIds(cardId);
        placementRepository.delete(placement);
        placementRepository.flush();
        if (placementRepository.countByCardId(cardId) == 0) {
            cardLabelRepository.deleteByCardId(cardId);
            cardLabelRepository.flush();
            cardRepository.deleteById(cardId);
            cardRepository.flush();
        }
        List<CardPlacement> remaining = placementRepository.findByColumnIdOrderByPositionAsc(columnId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setPosition(i);
        }
        return affectedBoards;
    }

    /**
     * Deletes card content that lost all of its placements, e.g. because its column was deleted.
     * Cards that are still placed on another board keep their content. Preserves the v1 behaviour
     * where deleting a column removed its cards.
     */
    @Transactional
    public void deleteUnplacedCards() {
        List<Card> unplaced = cardRepository.findWithoutPlacements();
        if (unplaced.isEmpty()) {
            return;
        }
        List<UUID> unplacedIds = unplaced.stream().map(Card::getId).toList();
        cardLabelRepository.deleteAll(cardLabelRepository.findByCardIdIn(unplacedIds));
        cardLabelRepository.flush();
        cardRepository.deleteAll(unplaced);
    }

    /**
     * Serializes card mutations (update/move) per board with a pessimistic write lock on the board
     * row, so concurrent moves can never renumber positions from stale snapshots
     * (specs/board.md «Синхронизация»). Same pattern as column creation.
     */
    private void lockBoard(UUID boardId) {
        boardRepository.findByIdForUpdate(boardId).orElseThrow(() -> new BoardNotFoundException(boardId));
    }

    private void reindex(List<CardPlacement> placements) {
        for (int i = 0; i < placements.size(); i++) {
            placements.get(i).setPosition(i);
        }
    }

    /** The card must be placed on the given board, otherwise the operation does not apply to it. */
    private CardPlacement requirePlacementInBoard(UUID boardId, UUID cardId) {
        return placementRepository
                .findByCardIdAndBoardId(cardId, boardId)
                .orElseThrow(() -> new CardNotFoundException(cardId));
    }

    private Card requireCard(UUID cardId) {
        return cardRepository.findById(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
    }

    private UUID resolveAssigneeId(String assigneeName) {
        if (assigneeName == null || assigneeName.isBlank()) {
            return null;
        }
        return userRepository
                .findByName(assigneeName.trim().toLowerCase(Locale.ROOT))
                .map(User::getId)
                .orElse(null);
    }

    /** Builds the read-model from the given placements, ordered as given, resolving card content. */
    private List<CardView> buildViews(List<CardPlacement> placements) {
        if (placements.isEmpty()) {
            return List.of();
        }
        List<UUID> cardIds =
                placements.stream().map(CardPlacement::getCardId).distinct().toList();
        Map<UUID, Card> cards =
                cardRepository.findAllById(cardIds).stream().collect(Collectors.toMap(Card::getId, card -> card));
        Map<UUID, List<UUID>> labelsByCard = cardLabelRepository.findByCardIdIn(cardIds).stream()
                .collect(Collectors.groupingBy(
                        CardLabel::getCardId, Collectors.mapping(CardLabel::getLabelId, Collectors.toList())));
        // One query for all cards: how many boards each of them is placed on (specs/board.md —
        // the attach button must be hidden once the card reached the cap).
        Map<UUID, Integer> boardCounts = placementRepository.findByCardIdIn(cardIds).stream()
                .collect(Collectors.groupingBy(CardPlacement::getCardId, Collectors.summingInt(ignored -> 1)));
        List<UUID> allLabelIds =
                labelsByCard.values().stream().flatMap(List::stream).distinct().toList();
        Map<UUID, String> labelNames = allLabelIds.isEmpty()
                ? Map.of()
                : labelRepository.findAllById(allLabelIds).stream()
                        .collect(Collectors.toMap(Label::getId, Label::getName));
        List<UUID> assigneeIds = cards.values().stream()
                .map(Card::getAssigneeId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, String> assigneeNames = assigneeIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(assigneeIds).stream()
                        .collect(Collectors.toMap(User::getId, User::getName));

        return placements.stream()
                .map(placement -> {
                    Card card = cards.get(placement.getCardId());
                    List<String> names = labelsByCard.getOrDefault(card.getId(), List.of()).stream()
                            .map(labelNames::get)
                            .filter(Objects::nonNull)
                            .toList();
                    String assigneeName = card.getAssigneeId() == null ? null : assigneeNames.get(card.getAssigneeId());
                    return new CardView(
                            card.getId(),
                            placement.getColumnId(),
                            card.getName(),
                            card.getDescription(),
                            card.getAssigneeId(),
                            assigneeName,
                            names,
                            placement.getPosition(),
                            boardCounts.getOrDefault(card.getId(), 0));
                })
                .toList();
    }

    private BoardColumn requireColumn(UUID boardId, UUID columnId) {
        return columnRepository
                .findByIdAndBoardId(columnId, boardId)
                .orElseThrow(() -> new BoardColumnNotFoundException(columnId));
    }

    private String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Card name must not be blank");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("Card name must be at most 255 characters");
        }
        return trimmed;
    }

    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
