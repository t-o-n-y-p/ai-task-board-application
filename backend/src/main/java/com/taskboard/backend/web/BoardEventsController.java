package com.taskboard.backend.web;

import com.taskboard.backend.board.BoardColumnService;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/boards")
public class BoardEventsController {

    private final BoardEventPublisher eventPublisher;
    private final BoardColumnService columnService;

    public BoardEventsController(BoardEventPublisher eventPublisher, BoardColumnService columnService) {
        this.eventPublisher = eventPublisher;
        this.columnService = columnService;
    }

    /** SSE stream of real-time board updates; requires an authenticated session like all APIs. */
    @GetMapping(value = "/{boardId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@PathVariable UUID boardId) {
        // Fail fast with 404 (instead of an event stream) if the board does not exist.
        columnService.list(boardId);
        return eventPublisher.subscribe(boardId);
    }
}
