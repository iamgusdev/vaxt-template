package com.valcub.integrations.security;

import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.context.VaxtContext;
import com.valcub.vaxt.model.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Rejects authenticated requests whose JWT session version has been superseded by
 * a password change, account deactivation, or role/position reassignment.
 */
@Component
public class SessionVersionInterceptor implements HandlerInterceptor {

    private final AccessRevisionPort accessRevisionPort;

    public SessionVersionInterceptor(AccessRevisionPort accessRevisionPort) {
        this.accessRevisionPort = accessRevisionPort;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        VaxtContext.currentUser().ifPresent(user -> {
            if (user.extra().containsKey(AccessRevisionPort.SESSION_VERSION_KEY)) {
                String userId = user.userId();
                long tokenVersion = extractSessionVersion(user);
                long currentVersion = accessRevisionPort.currentUserSessionVersion(userId);
                if (currentVersion > tokenVersion) {
                    SecurityContextHolder.clearContext();
                    throw new CredentialsExpiredException("Session has been revoked");
                }
            }
        });
        return true;
    }

    private static long extractSessionVersion(CurrentUser user) {
        Object raw = user.extra().get(AccessRevisionPort.SESSION_VERSION_KEY);
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw instanceof String s) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                return -1L;
            }
        }
        return -1L;
    }
}
