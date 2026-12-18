package com.careerfit.member.dto;

import java.time.OffsetDateTime;

public record SignupResponse(
        Long id,
        String email,
        String name,
        boolean hasProfile,
        Long primaryResumeId,
        OffsetDateTime lastLoginAt,
        OffsetDateTime createdAt
) {
}
