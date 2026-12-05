package com.valcub.modules.auth.commands;

import com.valcub.vaxt.annotation.PublicAccess;
import com.valcub.vaxt.autoconfigure.security.VaxtTokenCookieWriter;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.LoginResult;
import com.valcub.vaxt.model.ResponseCode;
import com.valcub.vaxt.port.Authenticator;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Vertical slice for user login ({@code POST /auth/login}).
 * Delegates credential &amp; captcha verification to {@link Authenticator} and writes {@code HttpOnly} cookies.
 */
@RestController
public class Login {

    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    public record Request(
            @NotBlank(message = "username must not be blank")
            @Size(max = 64, message = "username must not exceed 64 characters")
            String username,
            @NotBlank(message = "password must not be blank")
            @Size(max = 72, message = "password must not exceed 72 characters")
            String password,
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
        if (request.password().getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            return ApiResponse.fail(ResponseCode.REQ_INVALID_PARAM, "password must not exceed 72 UTF-8 bytes");
        }
        return authenticator.authenticate(
                        request.username().trim(),
                        request.password(),
                        request.captchaId(),
                        request.captchaCode())
                .fold(
                        result -> ApiResponse.ok(cookieWriter.applyAndWriteCookies(response, result)),
                        ApiResponse::fail
                );
    }
}
