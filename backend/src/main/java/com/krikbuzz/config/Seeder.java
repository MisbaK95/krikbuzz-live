package com.krikbuzz.config;

import com.krikbuzz.entity.*;
import com.krikbuzz.repository.*;
import com.krikbuzz.simulator.CricketEngine;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Runs before scheduling starts, so the demo match exists for the first tick. */
@Component
public class Seeder implements SmartInitializingSingleton {
    private final MatchRepository matches;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String email, password;

    public Seeder(MatchRepository matches, UserRepository users, PasswordEncoder encoder,
            @Value("${app.admin.email}") String email, @Value("${app.admin.password}") String password) {
        this.matches = matches; this.users = users; this.encoder = encoder;
        this.email = email.trim().toLowerCase(); this.password = password;
    }

    @Override public void afterSingletonsInstantiated() {
        if (!matches.existsById("demo")) {
            var m = new Match();
            m.id = "demo"; m.title = "Demo T20";
            m.teamA = CricketEngine.TEAMS.get(0); m.teamB = CricketEngine.TEAMS.get(1);
            matches.save(m);
        }
        if (!email.isBlank() && !password.isBlank()) {
            var u = users.findByEmail(email).orElseGet(User::new);
            // if someone signed up with the admin address first, take the account back with the configured password
            if (u.id == null || u.role != User.Role.ADMIN || !encoder.matches(password, u.passwordHash)) {
                u.email = email; u.name = "Admin"; u.passwordHash = encoder.encode(password); u.role = User.Role.ADMIN;
                users.save(u);
            }
        }
    }
}
