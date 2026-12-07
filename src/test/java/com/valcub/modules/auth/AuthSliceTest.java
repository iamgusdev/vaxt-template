package com.valcub.modules.auth;

import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.AuthUser;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.port.TokenProvider;
import com.valcub.vaxt.port.UserCredentialsProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthSliceTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenProvider tokenProvider;

    @Autowired
    UserCredentialsProvider credentialsProvider;

    @Autowired
    AccessRevisionPort accessRevisionPort;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void captchaAndSessionSlicesWorkWithVaxt() throws Exception {
        mockMvc.perform(get("/auth/captcha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.contentType").value("image/svg+xml"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("BIZ_AUTH_CAPTCHA_REQUIRED"));

        String token = tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("USER"), Map.of())
        );

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.organization.id").value("org-root"))
                .andExpect(jsonPath("$.data.authorities", hasSize(greaterThan(0))))
                .andExpect(jsonPath("$.data.menus", hasSize(greaterThan(0))));
    }

    @Test
    void credentialsProviderLoadsGrantedPermissionsAndSessionVersion() {
        Optional<AuthUser> loaded = credentialsProvider.loadByUsername("ADMIN");
        assertTrue(loaded.isPresent());
        assertTrue(loaded.get().enabled());
        assertTrue(loaded.get().user().roles().contains("users:query"));
        assertTrue(loaded.get().user().roles().contains("menus:query"));
        assertEquals("1", loaded.get().user().userId());
        assertTrue(loaded.get().user().extra().containsKey(AccessRevisionPort.SESSION_VERSION_KEY));
    }

    @Test
    void securityBoundariesRejectOverlongPasswordsUnauthenticatedAndRoleOnlyAccess() throws Exception {
        // Unauthenticated /auth/me -> 401
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized());

        // >72 UTF-8 byte password rejected cleanly (REQ_INVALID_PARAM), never 500
        String tooLongUtf8 = "密码".repeat(25); // 150 bytes, 50 chars
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"%s"}
                                """.formatted(tooLongUtf8)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("REQ_INVALID_PARAM"));

        // Role-only token (even with ADMIN role) without explicit authorities gets 403
        String roleOnlyToken = tokenProvider.createToken(
                new CurrentUser("1", "admin", Set.of("ADMIN", "USER"), Map.of())
        );

        mockMvc.perform(get("/users")
                        .header("Authorization", "Bearer " + roleOnlyToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/roles")
                        .header("Authorization", "Bearer " + roleOnlyToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/menus")
                        .header("Authorization", "Bearer " + roleOnlyToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/organizations")
                        .header("Authorization", "Bearer " + roleOnlyToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/positions")
                        .header("Authorization", "Bearer " + roleOnlyToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void revokedSessionVersionRejectsTokenWith401() throws Exception {
        String testUserId = "session-revocation-test-user";
        long beforeVersion = accessRevisionPort.currentUserSessionVersion(testUserId);
        String token = tokenProvider.createToken(
                new CurrentUser(testUserId, "admin", Set.of("users:query"), Map.of(
                        AccessRevisionPort.SESSION_VERSION_KEY, beforeVersion
                ))
        );

        accessRevisionPort.revokeUserSessions(testUserId);
        try {
            mockMvc.perform(get("/users")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        } finally {
            jdbc.update("DELETE FROM sys_user_session_version WHERE user_id = ?", testUserId);
        }
    }
}
