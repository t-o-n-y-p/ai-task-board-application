package com.taskboard.backend.web;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Server-Sent Events hub for real-time board updates (specs/board.md "Синхронизация").
 * Clients subscribe per board; column mutations publish a "columns-changed" event and the
 * client refetches the authoritative list.
 */
@Component
public class BoardEventPublisher {

    private static final Duration EMITTER_TIMEOUT = Duration.ofMinutes(30);

    private final Map<UUID, List<SseEmitter>> emittersByBoard = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID boardId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT.toMillis());
        emittersByBoard
                .computeIfAbsent(boardId, key -> new CopyOnWriteArrayList<>())
                .add(emitter);
        emitter.onCompletion(() -> remove(boardId, emitter));
        emitter.onTimeout(() -> {
            emitter.complete();
            remove(boardId, emitter);
        });
        emitter.onError(error -> remove(boardId, emitter));
        sendComment(emitter, "connected");
        return emitter;
    }

    /**
     * Commits the response immediately so the client's EventSource fires "onopen" without
     * waiting for the first real event (an idle stream otherwise sends no headers at all).
     * A comment event is invisible to named-event listeners on the client.
     */
    private void sendComment(SseEmitter emitter, String comment) {
        try {
            emitter.send(SseEmitter.event().comment(comment));
        } catch (IOException | IllegalStateException ex) {
            emitter.completeWithError(ex);
        }
    }

    public void publishColumnsChanged(UUID boardId) {
        sendEvent(boardId, "columns-changed");
    }

    public void publishCardsChanged(UUID boardId) {
        sendEvent(boardId, "cards-changed");
    }

    private void sendEvent(UUID boardId, String eventName) {
        List<SseEmitter> emitters = emittersByBoard.get(boardId);
        if (emitters == null) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data("{}"));
            } catch (IOException | IllegalStateException ex) {
                emitter.complete();
                remove(boardId, emitter);
            }
        }
    }

    private void remove(UUID boardId, SseEmitter emitter) {
        List<SseEmitter> emitters = emittersByBoard.get(boardId);
        if (emitters != null) {
            emitters.remove(emitter);
            if (emitters.isEmpty()) {
                emittersByBoard.remove(boardId, emitters);
            }
        }
    }
}
