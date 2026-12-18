package com.careerfit.member.dto;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import com.careerfit.member.entity.User;

/**
 * API 명세의 User 모양. 가입 · 로그인 · 내 정보 응답이 같이 쓴다. password_hash 는 넣지 않는다.
 */
public record UserResponse(
        Long id,
        String email,
        String name,
        boolean hasProfile,
        Long primaryResumeId,
        OffsetDateTime lastLoginAt,
        OffsetDateTime createdAt
) {
    private static final ZoneId RESPONSE_ZONE = ZoneId.of("Asia/Seoul");

    public static UserResponse of(User user, boolean hasProfile) {
        return new UserResponse(user.getId(), user.getEmail(), user.getName(), hasProfile,
                user.getPrimaryResumeId(), toSeoul(user.getLastLoginAt()), toSeoul(user.getCreatedAt()));
    }

    private static OffsetDateTime toSeoul(Instant instant) {
        return instant == null ? null : instant.atZone(RESPONSE_ZONE).toOffsetDateTime();
    }
}
