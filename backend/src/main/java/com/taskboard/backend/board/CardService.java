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
    private final UserRepository userRepository;
    private final LabelService labelService;

    public CardService(
            CardRepository cardRepository,
            CardLabelRepository cardLabelRepository,
            LabelRepository labelRepository,
            BoardColumnRepository columnRepository,
            UserRepository userRepository,
            LabelService labelService) {
        this.cardRepository = cardRepository;
        this.cardLabelRepository = cardLabelRepository;
        this.labelRepository = labelRepository;
        this.columnRepository = columnRepository;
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
