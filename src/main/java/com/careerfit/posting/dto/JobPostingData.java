package com.careerfit.posting.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;

public record JobPostingData(
        @JsonProperty("company") String saraminCompanyId,
        String externalId,
        String url,
        String title,
        String career,
        Integer minYears,
        Integer maxYears,
        String region,
        List<String> locationCodes,
        List<String> jobCodes,
        List<String> jobTypeCodes,
        String industryCode,
        String educationCode,
        String keywords,
        Instant postedAt,
        Instant deadline,
        String closeType,
        String rawContent,
        Instant modifiedAt
) {
}
