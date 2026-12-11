package com.taskboard.backend.board;

import com.taskboard.backend.user.User;
import com.taskboard.backend.user.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CardService {

    private final CardRepository cardRepository;
    private final CardLabelRepository cardLabelRepository;
    private final LabelRepository labelRepository;
    private final BoardColumnRepository columnRepository;
    private final BoardRepository boardRepository;
    private final UserRepository userRepository;
    private final LabelService labelService;

    public CardService(
            CardRepository cardRepository,
            CardLabelRepository cardLabelRepository,
            LabelRepository labelRepository,
            BoardColumnRepository columnRepository,
            BoardRepository boardRepository,
            UserRepository userRepository,
            LabelService labelService) {
        this.cardRepository = cardRepository;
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
            int position) {}

    /**
     * Lists all cards for every column of the given board. Returns a flat list; the client groups
     * them by columnId.
     */
    @Transactional(readOnly = true)
    public List<CardView> listByBoard(UUID boardId) {
        List<BoardColumn> columns = columnRepository.findByBoardIdOrderByPositionAsc(boardId);
        List<UUID> columnIds = columns.stream().map(BoardColumn::getId).toList();
        if (columnIds.isEmpty()) {
            return List.of();
        }
        return buildViews(cardRepository.findByColumnIdInOrderByPositionAsc(columnIds));
    }

    @Transactional(readOnly = true)
    public List<CardView> listByColumn(UUID boardId, UUID columnId) {
        requireColumn(boardId, columnId);
        return buildViews(cardRepository.findByColumnIdOrderByPositionAsc(columnId));
    }

    /**
     * Creates a card in the given column. Resolves the assignee by name (optional) and creates or
     * reuses labels by name. The card is appended at the end of the column.
     */
    @Transactional
    public CardView create(
            UUID boardId,
            UUID columnId,
            String name,
            String description,
            String assigneeName,
            List<String> labelNames) {
        BoardColumn column = requireColumn(boardId, columnId);
        String cardName = validateName(name);
        long count = cardRepository.countByColumnId(columnId);
        Card card = cardRepository.save(new Card(
                columnId, cardName, normalizeDescription(description), resolveAssigneeId(assigneeName), (int) count));

        if (labelNames != null && !labelNames.isEmpty()) {
            for (String labelName : labelNames) {
                Label label = labelService.findOrCreate(labelName);
                cardLabelRepository.save(new CardLabel(card.getId(), label.getId()));
            }
        }
        return buildViews(List.of(card)).get(0);
    }

    /**
     * Updates the card's name, description and assignee. When labelNames is not null the card's
     * labels are replaced with the given ones (find-or-create by name); null keeps them unchanged.
     */
    @Transactional
    public CardView update(
            UUID boardId, UUID cardId, String name, String description, String assigneeName, List<String> labelNames) {
        lockBoard(boardId);
        Card card = requireCardInBoard(boardId, cardId);
        card.update(validateName(name), normalizeDescription(description), resolveAssigneeId(assigneeName));
        if (labelNames != null) {
            cardLabelRepository.deleteByCardId(cardId);
            cardLabelRepository.flush();
            for (String labelName : labelNames) {
                Label label = labelService.findOrCreate(labelName);
                cardLabelRepository.save(new CardLabel(cardId, label.getId()));
            }
        }
        return buildViews(List.of(card)).get(0);
    }

    /**
     * Moves the card to the given position of the target column. Positions of both the source and
     * the target column are re-indexed so they stay contiguous (specs/board.md).
     */
    @Transactional
    public CardView move(UUID boardId, UUID cardId, UUID targetColumnId, int position) {
        lockBoard(boardId);
        Card card = requireCardInBoard(boardId, cardId);
        BoardColumn targetColumn = requireColumn(boardId, targetColumnId);
        List<Card> source = cardRepository.findByColumnIdOrderByPositionAsc(card.getColumnId());
        List<Card> target = cardRepository.findByColumnIdOrderByPositionAsc(targetColumnId);
        source.removeIf(c -> c.getId().equals(cardId));
        // No-op for cross-column moves; removes the card from its old slot for in-column moves.
        target.removeIf(c -> c.getId().equals(cardId));
        reindex(source);
        int index = Math.max(0, Math.min(position, target.size()));
        card.moveTo(targetColumn.getId(), index);
        target.add(index, card);
        reindex(target);
        return buildViews(List.of(card)).get(0);
    }

    /**
     * Deletes the card and re-indexes the remaining cards of its column so their positions stay
     * contiguous (specs/board.md). Label links are removed explicitly and by the DB cascade.
     */
    @Transactional
    public void delete(UUID boardId, UUID cardId) {
        lockBoard(boardId);
        Card card = requireCardInBoard(boardId, cardId);
        UUID columnId = card.getColumnId();
        cardLabelRepository.deleteByCardId(cardId);
        cardLabelRepository.flush();
        cardRepository.delete(card);
        cardRepository.flush();
        List<Card> remaining = cardRepository.findByColumnIdOrderByPositionAsc(columnId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setPosition(i);
        }
    }

    /**
     * Serializes card mutations (update/move) per board with a pessimistic write lock on the board
     * row, so concurrent moves can never renumber positions from stale snapshots
     * (specs/board.md «Синхронизация»). Same pattern as column creation.
     */
    private void lockBoard(UUID boardId) {
        boardRepository.findByIdForUpdate(boardId).orElseThrow(() -> new BoardNotFoundException(boardId));
    }

    private void reindex(List<Card> cards) {
        for (int i = 0; i < cards.size(); i++) {
            cards.get(i).setPosition(i);
        }
    }

    private Card requireCardInBoard(UUID boardId, UUID cardId) {
        Card card = cardRepository.findById(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
        columnRepository
                .findByIdAndBoardId(card.getColumnId(), boardId)
                .orElseThrow(() -> new BoardColumnNotFoundException(card.getColumnId()));
        return card;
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

    private List<CardView> buildViews(List<Card> cards) {
        if (cards.isEmpty()) {
            return List.of();
        }
        List<UUID> cardIds = cards.stream().map(Card::getId).toList();
        Map<UUID, List<UUID>> labelsByCard = cardLabelRepository.findByCardIdIn(cardIds).stream()
                .collect(Collectors.groupingBy(
                        CardLabel::getCardId, Collectors.mapping(CardLabel::getLabelId, Collectors.toList())));
        List<UUID> allLabelIds =
                labelsByCard.values().stream().flatMap(List::stream).distinct().toList();
        Map<UUID, String> labelNames = allLabelIds.isEmpty()
                ? Map.of()
                : labelRepository.findAllById(allLabelIds).stream()
                        .collect(Collectors.toMap(Label::getId, Label::getName));
        List<UUID> assigneeIds = cards.stream()
                .map(Card::getAssigneeId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, String> assigneeNames = assigneeIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(assigneeIds).stream()
                        .collect(Collectors.toMap(User::getId, User::getName));

        return cards.stream()
                .map(card -> {
                    List<String> names = labelsByCard.getOrDefault(card.getId(), List.of()).stream()
                            .map(labelNames::get)
                            .filter(Objects::nonNull)
                            .toList();
                    String assigneeName = card.getAssigneeId() == null ? null : assigneeNames.get(card.getAssigneeId());
                    return new CardView(
                            card.getId(),
                            card.getColumnId(),
                            card.getName(),
                            card.getDescription(),
                            card.getAssigneeId(),
                            assigneeName,
                            names,
                            card.getPosition());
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
