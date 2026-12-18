package com.priceintel.controller;

import com.priceintel.security.JwtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import com.priceintel.domain.UserAccount;
import com.priceintel.repository.UserAccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Locale;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthenticationManager authentication;
    private final JwtService jwt;
    private final UserAccountRepository accounts;
    private final PasswordEncoder passwords;
    public AuthController(AuthenticationManager authentication, JwtService jwt,
                          UserAccountRepository accounts, PasswordEncoder passwords) {
        this.authentication = authentication;
        this.jwt = jwt;
        this.accounts = accounts;
        this.passwords = passwords;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (accounts.existsByEmailIgnoreCase(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists for this email");
        var account = new UserAccount();
        account.setEmail(email);
        account.setPasswordHash(passwords.encode(request.password()));
        account.setRoles("ROLE_USER");
        account.setEnabled(true);
        account.setCreatedAt(Instant.now());
        accounts.save(account);
        return new AuthResponse(jwt.generateToken(email), "Bearer", email);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        authentication.authenticate(new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        return new AuthResponse(jwt.generateToken(request.username()), "Bearer", request.username());
    }

    public record LoginRequest(@Email String username, @NotBlank String password) {}
    public record RegisterRequest(@Email @NotBlank String email, @NotBlank @Size(min = 10, max = 100) String password) {}
    public record AuthResponse(String accessToken, String tokenType, String username) {}
}
