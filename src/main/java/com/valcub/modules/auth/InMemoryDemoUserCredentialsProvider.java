package com.valcub.modules.auth;

import com.valcub.vaxt.model.AuthUser;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.UserCredentialsProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Sample {@link UserCredentialsProvider} for out-of-the-box template startup.
 * Replace with a database-backed lookup in production projects.
 */
@Component
public class InMemoryDemoUserCredentialsProvider implements UserCredentialsProvider {

    private final Map<String, AuthUser> users;

    public InMemoryDemoUserCredentialsProvider(PasswordEncoder passwordEncoder) {
        String demoHash = passwordEncoder.encode("Demo@123");
        String adminHash = passwordEncoder.encode("Admin@123");
        this.users = Map.of(
                "demo", new AuthUser(
                        new CurrentUser(1001L, "demo", Set.of("USER", "order:read", "order:write"), Map.of()),
                        demoHash),
                "admin", new AuthUser(
                        new CurrentUser(1L, "admin", Set.of("ADMIN", "USER", "order:read", "order:write"), Map.of()),
                        adminHash)
        );
    }

    @Override
    public Optional<AuthUser> loadByUsername(String username) {
        return Optional.ofNullable(users.get(username));
    }
}
