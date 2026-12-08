package org.example.expenseapi.controller;

import jakarta.validation.Valid;
import org.example.expenseapi.dto.LoginRequest;
import org.example.expenseapi.dto.RegisterRequest;
import org.example.expenseapi.dto.TokenResponse;
import org.example.expenseapi.dto.UserResponse;
import org.example.expenseapi.model.Currency;
import org.example.expenseapi.model.User;
import org.example.expenseapi.repository.CurrencyRepository;
import org.example.expenseapi.repository.UserRepository;
import org.example.expenseapi.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;

@RestController
public class AuthAndHealthController {

    private final UserRepository userRepository;
    private final CurrencyRepository currencyRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthAndHealthController(
            UserRepository userRepository,
            CurrencyRepository currencyRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.currencyRepository = currencyRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest body) {
        String normalizedUsername = body.username().trim();
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username already exists");
        }

        Currency defaultCurrency = null;
        if (body.defaultCurrencyId() != null) {
            defaultCurrency = currencyRepository.findById(body.defaultCurrencyId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Default currency not found"));
        }

        String displayName = (body.name() != null && !body.name().isBlank())
                ? body.name().trim()
                : normalizedUsername;

        String hashed = passwordEncoder.encode(body.password());
        User saved = userRepository.save(new User(displayName, normalizedUsername, hashed, "user", defaultCurrency));
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(saved));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest body) {
        User user = userRepository.findByUsername(body.username().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(body.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }

        String token = jwtService.generateToken(user);
        return ResponseEntity.ok(new TokenResponse(token, "Bearer"));
    }

    @GetMapping("/healthz/live")
    public ResponseEntity<?> liveness() {
        return ResponseEntity.ok(Map.of(
                "status", "alive",
                "timestamp", Instant.now().toString()
        ));
    }

    @GetMapping("/healthz/ready")
    public ResponseEntity<?> readiness() {
        try {
            userRepository.count();
            return ResponseEntity.ok(Map.of(
                    "status", "ready",
                    "timestamp", Instant.now().toString()
            ));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "status", "unavailable",
                    "timestamp", Instant.now().toString()
            ));
        }
    }
}