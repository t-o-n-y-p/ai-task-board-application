package com.taskboard.backend.web;

import com.taskboard.backend.board.BoardColumn;
import com.taskboard.backend.board.BoardColumnService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
@RequestMapping("/api/boards/{boardId}/columns")
public class BoardColumnController {

    private final BoardColumnService columnService;
    private final BoardEventPublisher eventPublisher;

    public BoardColumnController(BoardColumnService columnService, BoardEventPublisher eventPublisher) {
        this.columnService = columnService;
        this.eventPublisher = eventPublisher;
    }

    public record ColumnRequest(@NotBlank @Size(max = 255) String name) {}

    public record ColumnResponse(UUID id, String name, int position) {

        static ColumnResponse from(BoardColumn column) {
            return new ColumnResponse(column.getId(), column.getName(), column.getPosition());
        }
    }

    @GetMapping
    public List<ColumnResponse> list(@PathVariable UUID boardId) {
        return columnService.list(boardId).stream().map(ColumnResponse::from).toList();
    }

    @PostMapping
    public ResponseEntity<ColumnResponse> create(
            @PathVariable UUID boardId, @Valid @RequestBody ColumnRequest request) {
        BoardColumn column = columnService.create(boardId, request.name());
        eventPublisher.publishColumnsChanged(boardId);
        return ResponseEntity.created(URI.create("/api/boards/" + boardId + "/columns/" + column.getId()))
                .body(ColumnResponse.from(column));
    }

    @PutMapping("/{columnId}")
    public ColumnResponse rename(
            @PathVariable UUID boardId, @PathVariable UUID columnId, @Valid @RequestBody ColumnRequest request) {
        BoardColumn column = columnService.rename(boardId, columnId, request.name());
        eventPublisher.publishColumnsChanged(boardId);
        return ColumnResponse.from(column);
    }

    @DeleteMapping("/{columnId}")
    public ResponseEntity<Void> delete(@PathVariable UUID boardId, @PathVariable UUID columnId) {
        columnService.delete(boardId, columnId);
        eventPublisher.publishColumnsChanged(boardId);
        return ResponseEntity.noContent().build();
    }
}
