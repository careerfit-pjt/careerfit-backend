package com.careerfit.global.auth;

import java.nio.charset.StandardCharsets;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml 의 careerfit.jwt.* 값.
 * secret 이 비었거나 짧으면 서버가 뜰 때 바로 실패시킨다 (약한 키로 토큰이 발급되지 않게).
 */
@ConfigurationProperties(prefix = "careerfit.jwt")
public record JwtProperties(String secret, long expiresIn) {

    private static final int MIN_SECRET_BYTES = 32; // HS256 키 최소 길이

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET 을 32바이트 이상으로 .env 에 넣어 주세요.");
        }
        if (expiresIn <= 0) {
            throw new IllegalStateException("careerfit.jwt.expires-in 은 1 이상이어야 해요.");
        }
    }
}
