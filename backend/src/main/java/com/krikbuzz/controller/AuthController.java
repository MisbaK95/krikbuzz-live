package com.krikbuzz.controller;

import com.krikbuzz.dto.Requests;
import com.krikbuzz.entity.User;
import com.krikbuzz.exception.ApiException;
import com.krikbuzz.repository.UserRepository;
import com.krikbuzz.security.JwtService;
import com.krikbuzz.service.RateLimiter;
import java.nio.charset.StandardCharsets;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RateLimiter loginLimit = new RateLimiter(20, 60_000);

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users; this.encoder = encoder; this.jwt = jwt;
    }

    @GetMapping("/health")
    Map<String, String> health() { return Map.of("status", "ok"); }

    @PostMapping("/auth/signup")
    Map<String, Object> signup(@Valid @RequestBody Requests.Signup r) {
        if (r.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ApiException(HttpStatus.BAD_REQUEST, "password is too long");
        var u = new User();
        u.email = r.email().trim().toLowerCase(); u.name = r.name().trim(); u.passwordHash = encoder.encode(r.password());
        if (users.findByEmail(u.email).isPresent()) throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        return session(users.save(u));
    }

    @PostMapping("/auth/login")
    Map<String, Object> login(@Valid @RequestBody Requests.Login r) {
        if (!loginLimit.tryAcquire(r.email().trim().toLowerCase(), System.currentTimeMillis()))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts, wait a minute");
        var u = users.findByEmail(r.email().trim().toLowerCase())
                .filter(x -> encoder.matches(r.password(), x.passwordHash))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Wrong email or password"));
        return session(u);
    }

    private Map<String, Object> session(User u) {
        return Map.of("token", jwt.issue(u),
                "user", Map.of("id", u.id, "email", u.email, "name", u.name, "role", u.role.name().toLowerCase()));
    }
}
