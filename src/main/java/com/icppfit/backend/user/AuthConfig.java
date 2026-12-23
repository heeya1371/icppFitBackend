package com.icppfit.backend.user;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 로그인이 필요한 경로. 컨트롤러는 @RequestAttribute Long userId로 본인 ID를 받는다. */
@Configuration
public class AuthConfig implements WebMvcConfigurer {

    private final AuthService auth;

    public AuthConfig(AuthService auth) { this.auth = auth; }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
                req.setAttribute("userId", auth.authenticate(req.getHeader("Authorization")));
                return true;
            }
        }).addPathPatterns("/api/me", "/api/busy-times/**", "/api/participations/**", "/api/recommendations",
                "/api/programs/matches", "/api/programs/{id:\\d+}");
        // TODO: 관리자 로그인 화면이 생기면 /api/admin/** 에 ADMIN 권한 검사를 추가한다.
    }
}
