package com.careerfit.member.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import com.careerfit.member.entity.UserProfile;

/**
 * API 명세의 Profile 모양 (가입 폼 칸 + 알림 설정 + updated_at). GET · PUT /me/profile 이 같이 쓴다.
 */
public record ProfileResponse(
        List<String> desiredRoles,
        List<String> desiredIndustries,
        List<String> desiredRegions,
        int careerYears,
        LocalDate graduationDate,
        String educationLevel,
        List<String> employmentTypes,
        List<String> skills,
        List<String> certificates,
        boolean alertEnabled,
        int alertMinScore,
        OffsetDateTime updatedAt
) {
    private static final ZoneId RESPONSE_ZONE = ZoneId.of("Asia/Seoul");

    public static ProfileResponse of(UserProfile profile) {
        return new ProfileResponse(
                List.copyOf(profile.getDesiredRoles()),
                List.copyOf(profile.getDesiredIndustries()),
                List.copyOf(profile.getDesiredRegions()),
                profile.getCareerYears() == null ? 0 : profile.getCareerYears(),
                profile.getGraduationDate(),
                profile.getEducationLevel(),
                List.copyOf(profile.getEmploymentTypes()),
                List.copyOf(profile.getSkills()),
                List.copyOf(profile.getCertificates()),
                profile.getAlertEnabled(),
                profile.getAlertMinScore(),
                toSeoul(profile.getUpdatedAt()));
    }

    private static OffsetDateTime toSeoul(Instant instant) {
        return instant == null ? null : instant.atZone(RESPONSE_ZONE).toOffsetDateTime();
    }
}
