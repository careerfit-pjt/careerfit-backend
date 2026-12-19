package com.careerfit.global.auth;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Authorization: Bearer <토큰> 을 검사해 회원 번호를 요청에 담는다.
 * 토큰이 없거나 · 형식이 틀리거나 · 서명이 틀리거나 · 만료면 401 UNAUTHORIZED.
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    static final String USER_ID_ATTRIBUTE = AuthInterceptor.class.getName() + ".userId";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (CorsUtils.isPreFlightRequest(request)) {
            return true;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Long userId = jwtProvider.parseUserId(header.substring(BEARER_PREFIX.length()).trim())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        request.setAttribute(USER_ID_ATTRIBUTE, userId);
        return true;
    }
}
