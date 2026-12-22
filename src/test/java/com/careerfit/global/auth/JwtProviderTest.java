package com.careerfit.global.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class JwtProviderTest {

    private static final String SECRET = "test-only-secret-key-for-careerfit-0123456789";
    private static final Instant NOW = Instant.parse("2026-12-17T01:00:00Z");

    private final JwtProvider provider = providerAt(NOW, SECRET);

    @Test
    void 발급한_토큰에서_회원_번호를_꺼낸다() {
        String token = provider.issue(12L);

        assertThat(provider.parseUserId(token)).contains(12L);
    }

    @Test
    void 만료된_토큰은_거절한다() {
        String token = provider.issue(12L);

        assertThat(providerAt(NOW.plusSeconds(3599), SECRET).parseUserId(token)).contains(12L);
        assertThat(providerAt(NOW.plusSeconds(3601), SECRET).parseUserId(token)).isEmpty();
    }

    @Test
    void 서명이_맞고_만료된_토큰만_만료로_본다() {
        String token = provider.issue(12L);

        assertThat(providerAt(NOW.plusSeconds(3599), SECRET).isExpired(token)).isFalse();
        assertThat(providerAt(NOW.plusSeconds(3601), SECRET).isExpired(token)).isTrue();
        // 다른 키로 서명했으면 만료됐어도 만료가 아니라 틀린 토큰
        String forged = providerAt(NOW, "another-secret-key-for-careerfit-9876543210").issue(12L);
        assertThat(providerAt(NOW.plusSeconds(3601), SECRET).isExpired(forged)).isFalse();
        assertThat(provider.isExpired("not-a-jwt")).isFalse();
        assertThat(provider.isExpired("")).isFalse();
    }

    @Test
    void 다른_키로_서명한_토큰은_거절한다() {
        String token = providerAt(NOW, "another-secret-key-for-careerfit-9876543210").issue(12L);

        assertThat(provider.parseUserId(token)).isEmpty();
    }

    @Test
    void 형식이_틀린_토큰은_거절한다() {
        assertThat(provider.parseUserId("not-a-jwt")).isEmpty();
        assertThat(provider.parseUserId("")).isEmpty();
    }

    @Test
    void 짧은_키로는_서버가_뜨지_않는다() {
        assertThatThrownBy(() -> new JwtProperties("short", 3600))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties(null, 3600))
                .isInstanceOf(IllegalStateException.class);
    }

    private static JwtProvider providerAt(Instant now, String secret) {
        return JwtProvider.of(new JwtProperties(secret, 3600), Clock.fixed(now, ZoneOffset.UTC));
    }
}
