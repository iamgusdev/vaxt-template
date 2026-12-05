package com.valcub.integrations.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Registers security-related MVC interceptors.
 */
@Configuration
public class WebSecurityMvcConfig implements WebMvcConfigurer {

    private final SessionVersionInterceptor sessionVersionInterceptor;

    public WebSecurityMvcConfig(SessionVersionInterceptor sessionVersionInterceptor) {
        this.sessionVersionInterceptor = sessionVersionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessionVersionInterceptor);
    }
}
