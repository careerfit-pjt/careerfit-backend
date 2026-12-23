package com.careerfit.recommend.dto;

import java.time.OffsetDateTime;

/**
 * 추천 한 줄 (5-02). 추천 단위는 공고가 아니라 부문이라, 같은 공고의 부문 2개가 따로 나올 수 있다.
 * has_requirements: 요건이 정리된 부문인지. false 면 요건 판정 · 분석이 안 되는 부문 → 화면이 "요건 미정리" 표시
 */
public record RecommendationResponse(
        double score,
        String reason,
        PositionRef position,
        JobPostingRef jobPosting,
        CompanyRef company,
        OffsetDateTime createdAt,
        boolean hasRequirements
) {

    public record PositionRef(Long id, String name) {
    }

    public record JobPostingRef(Long id, String title, OffsetDateTime deadline) {
    }

    public record CompanyRef(Long id, String name) {
    }
}
