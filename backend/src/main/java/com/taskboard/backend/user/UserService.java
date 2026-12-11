package com.taskboard.backend.user;

import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Logs the user in. If no user exists with the given name, the user is created and logged in
     * immediately (see specs/login.md). User names are case-insensitive.
     */
    @Transactional
    public User login(String username, String password) {
        String normalizedName = username.trim().toLowerCase(Locale.ROOT);
        Optional<User> existing = userRepository.findByName(normalizedName);
        if (existing.isPresent()) {
            User user = existing.get();
            if (!passwordEncoder.matches(password, user.getPasswordHash())) {
                throw new InvalidCredentialsException();
            }
            return user;
        }
        try {
            return userRepository.saveAndFlush(new User(normalizedName, passwordEncoder.encode(password)));
        } catch (DataIntegrityViolationException ex) {
            // A concurrent request registered the same name: treat it as an existing user.
            return userRepository
                    .findByName(normalizedName)
                    .filter(user -> passwordEncoder.matches(password, user.getPasswordHash()))
                    .orElseThrow(InvalidCredentialsException::new);
        }
    }

    @Transactional(readOnly = true)
    public User findByName(String name) {
        return userRepository
                .findByName(name.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new InvalidCredentialsException());
    }
}
