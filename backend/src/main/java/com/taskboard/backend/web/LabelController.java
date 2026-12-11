package com.taskboard.backend.web;

import com.taskboard.backend.board.Label;
import com.taskboard.backend.board.LabelService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/labels")
public class LabelController {

    private final LabelService labelService;

    public LabelController(LabelService labelService) {
        this.labelService = labelService;
    }

    public record LabelRequest(@NotBlank @Size(max = 255) String name) {}

    public record LabelResponse(java.util.UUID id, String name) {

        static LabelResponse from(Label label) {
            return new LabelResponse(label.getId(), label.getName());
        }
    }

    /** Returns up to 5 label names starting with the given prefix, for autocomplete. */
    @GetMapping("/suggestions")
    public List<LabelResponse> suggest(@RequestParam(defaultValue = "") String prefix) {
        return labelService.suggest(prefix, 5).stream().map(LabelResponse::from).toList();
    }

    /** Creates a new label (or returns existing one with the same name). */
    @PostMapping
    public LabelResponse create(@Valid @RequestBody LabelRequest request) {
        return LabelResponse.from(labelService.findOrCreate(request.name()));
    }
}
