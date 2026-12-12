package com.taskboard.backend.web;

import com.taskboard.backend.board.Board;
import com.taskboard.backend.board.BoardService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/boards")
public class BoardController {

    private final BoardService boardService;

    public BoardController(BoardService boardService) {
        this.boardService = boardService;
    }

    public record BoardRequest(@NotBlank @Size(max = 255) String name) {}

    public record BoardResponse(UUID id, String name) {

        static BoardResponse from(Board board) {
            return new BoardResponse(board.getId(), board.getName());
        }
    }

    public record BoardPageResponse(
            List<BoardResponse> content, int page, int size, long totalElements, int totalPages) {}

    @GetMapping
    public BoardPageResponse list(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        Page<Board> result = boardService.list(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        List<BoardResponse> content =
                result.getContent().stream().map(BoardResponse::from).toList();
        return new BoardPageResponse(
                content, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping("/suggestions")
    public List<BoardResponse> suggest(
            @RequestParam(name = "prefix", defaultValue = "") String prefix,
            @RequestParam(name = "excludeBoardId", required = false) UUID excludeBoardId) {
        return boardService.suggest(prefix, excludeBoardId).stream()
                .map(BoardResponse::from)
                .toList();
    }

    @PostMapping
    public ResponseEntity<BoardResponse> create(@Valid @RequestBody BoardRequest request) {
        Board board = boardService.create(request.name());
        return ResponseEntity.created(URI.create("/api/boards/" + board.getId()))
                .body(BoardResponse.from(board));
    }

    @PutMapping("/{id}")
    public BoardResponse rename(@PathVariable UUID id, @Valid @RequestBody BoardRequest request) {
        return BoardResponse.from(boardService.rename(id, request.name()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        boardService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
