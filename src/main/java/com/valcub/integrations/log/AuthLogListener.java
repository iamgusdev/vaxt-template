package com.valcub.integrations.log;

import com.valcub.vaxt.event.LoginFailedEvent;
import com.valcub.vaxt.event.LoginSucceededEvent;
import com.valcub.vaxt.event.LogoutEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Listener recording authentication logs (login success, login failure, logout).
 * Extend this class to persist auth logs to your database or log pipeline.
 */
@Component
public class AuthLogListener {

    private static final Logger log = LoggerFactory.getLogger(AuthLogListener.class);

    @EventListener
    public void onLoginSucceeded(LoginSucceededEvent event) {
        log.info("Login succeeded [userId={}, username={}, ip={}, traceId={}]",
                event.userId(), event.username(), event.clientIp(), event.traceId());
    }

    @EventListener
    public void onLoginFailed(LoginFailedEvent event) {
        log.warn("Login failed [username={}, reason={}, ip={}, traceId={}]",
                event.username(), event.reasonCode(), event.clientIp(), event.traceId());
    }

    @EventListener
    public void onLogout(LogoutEvent event) {
        log.info("Logout [userId={}, username={}, ip={}, traceId={}]",
                event.userId(), event.username(), event.clientIp(), event.traceId());
    }
}
