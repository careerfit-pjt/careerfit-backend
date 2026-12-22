package com.careerfit.global.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import javax.crypto.SecretKey;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 로그인 토큰(JWT, HS256) 발급 · 검사. 토큰에는 회원 번호(sub)와 발급 · 만료 시각만 넣는다.
 * 빈 등록은 JwtConfig.
 */
@RequiredArgsConstructor
public class JwtProvider {

    private final SecretKey key;
    @Getter
    private final long expiresIn;
    private final Clock clock;

    public static JwtProvider of(JwtProperties properties, Clock clock) {
        SecretKey key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        return new JwtProvider(key, properties.expiresIn(), clock);
    }

    public String issue(Long userId) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expiresIn)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 서명은 맞는데 만료된 토큰인지 (parseUserId 가 빈 값일 때 이유를 나눠 401 코드를 다르게 주려고).
     * 화면은 TOKEN_EXPIRED 면 "다시 로그인해 주세요"로 로그인 화면에 보낸다. 서명이 틀린 토큰은 false
     */
    public boolean isExpired(String token) {
        try {
            Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token);
            return false;
        } catch (ExpiredJwtException e) {
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    /** 서명이 맞고 만료 전이면 회원 번호, 아니면 빈 값 */
    public Optional<Long> parseUserId(String token) {
        try {
            String subject = Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload()
                    .getSubject();
            return Optional.of(Long.parseLong(subject));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
