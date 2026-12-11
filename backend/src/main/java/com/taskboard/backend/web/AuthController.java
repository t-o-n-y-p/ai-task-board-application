package com.taskboard.backend.web;

import com.taskboard.backend.user.User;
import com.taskboard.backend.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    public record LoginRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z]{2,16}") String username,
            @NotBlank @Size(min = 8) String password) {}

    public record UserResponse(UUID id, String name) {

        static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getName());
        }
    }

    @PostMapping("/login")
    public void login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse)
            throws IOException {
        User user = userService.login(request.username(), request.password());
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.getName(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        // Session-fixation protection: Spring Session invalidates the old session and issues a
        // new id cookie. saveContext persists the context into the PostgreSQL-backed session
        // immediately, even if the response never commits (e.g. an SSE stream).
        securityContextRepository.saveContext(context, httpRequest, httpResponse);
    }

    @GetMapping("/me")
    public UserResponse me(Principal principal) {
        return UserResponse.from(userService.findByName(principal.getName()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            // Invalidates the session in the database and forgets the id cookie
            session.invalidate();
        }
        return ResponseEntity.noContent().build();
    }
}
