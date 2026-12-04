package com.valcub.modules.auth.commands;

import com.valcub.vaxt.annotation.PublicAccess;
import com.valcub.vaxt.autoconfigure.security.VaxtTokenCookieWriter;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.LoginResult;
import com.valcub.vaxt.port.Authenticator;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vertical slice for user login ({@code POST /auth/login}).
 * Delegates credential &amp; captcha verification to {@link Authenticator} and writes {@code HttpOnly} cookies.
 */
@RestController
public class Login {

    public record Request(
            @NotBlank(message = "username must not be blank") String username,
            @NotBlank(message = "password must not be blank") String password,
            String captchaId,
            String captchaCode
    ) {
    }

    private final Authenticator authenticator;
    private final VaxtTokenCookieWriter cookieWriter;

    public Login(Authenticator authenticator, VaxtTokenCookieWriter cookieWriter) {
        this.authenticator = authenticator;
        this.cookieWriter = cookieWriter;
    }

    @PublicAccess
    @PostMapping("/auth/login")
    public ApiResponse<LoginResult> handle(@Valid @RequestBody Request request, HttpServletResponse response) {
        return authenticator.authenticate(
                        request.username(),
                        request.password(),
                        request.captchaId(),
                        request.captchaCode())
                .fold(
                        result -> ApiResponse.ok(cookieWriter.applyAndWriteCookies(response, result)),
                        ApiResponse::fail
                );
    }
}
