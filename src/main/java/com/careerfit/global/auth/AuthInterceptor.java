package com.careerfit.global.auth;

import java.util.Arrays;
import java.util.Optional;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Authorization: Bearer <토큰> 을 검사해 회원 번호를 요청에 담는다.
 * 토큰이 없거나 · 형식이 틀리거나 · 서명이 틀리면 401 UNAUTHORIZED, 서명은 맞는데 만료면 401 TOKEN_EXPIRED.
 * 단, 컨트롤러가 @LoginUser(required = false) 를 받으면 (로그인 선택: 공고 목록 · 상세 · 기업)
 * - 토큰이 없거나 만료됐으면 비회원으로 통과시킨다. 화면에 저장된 토큰이 만료돼도 공고는 계속 볼 수 있게
 * - 서명이 틀리거나 형식이 틀린 토큰은 그대로 401 (2-10 부터의 동작. 위조 · 깨진 토큰을 조용히 넘기지 않음)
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
        if (header == null && allowsGuest(handler)) {
            return true; // 비로그인 손님: 회원 번호 없이 통과 → @LoginUser(required = false) 에 null
        }
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        Optional<Long> userId = jwtProvider.parseUserId(token);
        if (userId.isEmpty()) {
            if (!jwtProvider.isExpired(token)) {
                throw new BusinessException(ErrorCode.UNAUTHORIZED);
            }
            if (allowsGuest(handler)) {
                return true; // 만료된 토큰: 로그인 선택 API 는 비회원으로
            }
            throw new BusinessException(ErrorCode.TOKEN_EXPIRED);
        }
        request.setAttribute(USER_ID_ATTRIBUTE, userId.get());
        return true;
    }

    /** 이 API가 @LoginUser(required = false) 파라미터를 받는지 (= 비로그인도 부를 수 있는지) */
    private boolean allowsGuest(Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return false; // 없는 주소 등 컨트롤러가 아닌 곳은 그대로 로그인 필요
        }
        return Arrays.stream(method.getMethodParameters())
                .map(parameter -> parameter.getParameterAnnotation(LoginUser.class))
                .anyMatch(loginUser -> loginUser != null && !loginUser.required());
    }
}
