package com.taskboard.backend.web;

import com.taskboard.backend.user.UserRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserSuggestionController {

    private static final int MAX_SUGGESTIONS = 5;

    private final UserRepository userRepository;

    public UserSuggestionController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public record UserSuggestion(String name) {}

    /** Returns up to 5 user names starting with the given prefix, for autocomplete. */
    @GetMapping("/suggestions")
    public List<UserSuggestion> suggest(@RequestParam(defaultValue = "") String prefix) {
        if (prefix == null || prefix.isBlank()) {
            return List.of();
        }
        String normalized = prefix.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByNameStartingWithOrderByNameAsc(normalized).stream()
                .limit(MAX_SUGGESTIONS)
                .map(user -> new UserSuggestion(user.getName()))
                .toList();
    }
}
