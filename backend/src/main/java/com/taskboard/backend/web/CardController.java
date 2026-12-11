package com.taskboard.backend.web;

import com.taskboard.backend.board.CardService;
import com.taskboard.backend.board.CardService.CardView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/boards/{boardId}")
public class CardController {

    private final CardService cardService;
    private final BoardEventPublisher eventPublisher;

    public CardController(CardService cardService, BoardEventPublisher eventPublisher) {
        this.cardService = cardService;
        this.eventPublisher = eventPublisher;
    }

    public record CardRequest(
            @NotBlank @Size(max = 255) String name,
            @Size(max = 10000) String description,
            @Size(max = 16) String assigneeName,
            @Size(max = 50) List<@NotBlank @Size(max = 255) String> labelNames) {}

    public record MoveRequest(
            @NotNull UUID columnId, @PositiveOrZero int position) {}

    @GetMapping("/cards")
    public List<CardView> listAll(@PathVariable UUID boardId) {
        return cardService.listByBoard(boardId);
    }

    @GetMapping("/columns/{columnId}/cards")
    public List<CardView> listByColumn(@PathVariable UUID boardId, @PathVariable UUID columnId) {
        return cardService.listByColumn(boardId, columnId);
    }

    @PostMapping("/columns/{columnId}/cards")
    public ResponseEntity<CardView> create(
            @PathVariable UUID boardId, @PathVariable UUID columnId, @Valid @RequestBody CardRequest request) {
        CardView card = cardService.create(
                boardId, columnId, request.name(), request.description(), request.assigneeName(), request.labelNames());
        eventPublisher.publishCardsChanged(boardId);
        return ResponseEntity.created(URI.create("/api/boards/" + boardId + "/cards/" + card.id()))
                .body(card);
    }

    @PutMapping("/cards/{cardId}")
    public CardView update(
            @PathVariable UUID boardId, @PathVariable UUID cardId, @Valid @RequestBody CardRequest request) {
        CardView card = cardService.update(
                boardId, cardId, request.name(), request.description(), request.assigneeName(), request.labelNames());
        eventPublisher.publishCardsChanged(boardId);
        return card;
    }

    @PutMapping("/cards/{cardId}/move")
    public CardView move(
            @PathVariable UUID boardId, @PathVariable UUID cardId, @Valid @RequestBody MoveRequest request) {
        CardView card = cardService.move(boardId, cardId, request.columnId(), request.position());
        eventPublisher.publishCardsChanged(boardId);
        return card;
    }

    @DeleteMapping("/cards/{cardId}")
    public ResponseEntity<Void> delete(@PathVariable UUID boardId, @PathVariable UUID cardId) {
        cardService.delete(boardId, cardId);
        eventPublisher.publishCardsChanged(boardId);
        return ResponseEntity.noContent().build();
    }
}
