package com.taskboard.backend.board;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LabelService {

    private static final int MAX_SUGGESTIONS = 5;

    private final LabelRepository labelRepository;

    public LabelService(LabelRepository labelRepository) {
        this.labelRepository = labelRepository;
    }

    /**
     * Finds an existing label by name or creates a new one. Labels are global (not scoped to a
     * board), so the same name is reused across the application.
     */
    @Transactional
    public Label findOrCreate(String name) {
        String trimmed = validateName(name);
        return labelRepository.findByName(trimmed).orElseGet(() -> labelRepository.save(new Label(trimmed)));
    }

    @Transactional(readOnly = true)
    public List<Label> suggest(String prefix, int limit) {
        if (prefix == null || prefix.isBlank()) {
            return List.of();
        }
        int max = Math.min(limit <= 0 ? MAX_SUGGESTIONS : limit, MAX_SUGGESTIONS);
        return labelRepository.findByNameStartingWithIgnoreCaseOrderByNameAsc(prefix.trim()).stream()
                .limit(max)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<Label> findById(UUID id) {
        return labelRepository.findById(id);
    }

    private String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Label name must not be blank");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 255) {
            throw new IllegalArgumentException("Label name must be at most 255 characters");
        }
        return trimmed;
    }
}
