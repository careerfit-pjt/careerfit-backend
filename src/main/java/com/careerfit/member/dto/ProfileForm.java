package com.careerfit.member.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 검사를 마친 가입 폼 값 (2-07). ProfileRequest.toForm() 이 만들고 UserProfile 에 그대로 담는다.
 * 배열은 앞뒤 공백을 정리하고 중복을 뺀 값이며, 선택 칸을 안 보냈으면 빈 배열이다.
 */
public record ProfileForm(
        List<String> desiredRoles,
        List<String> desiredIndustries,
        List<String> desiredRegions,
        int careerYears,
        LocalDate graduationDate,
        String educationLevel,
        List<String> employmentTypes,
        List<String> skills,
        List<String> certificates
) {
    public ProfileForm {
        desiredRoles = List.copyOf(desiredRoles);
        desiredIndustries = List.copyOf(desiredIndustries);
        desiredRegions = List.copyOf(desiredRegions);
        employmentTypes = List.copyOf(employmentTypes);
        skills = List.copyOf(skills);
        certificates = List.copyOf(certificates);
    }
}
