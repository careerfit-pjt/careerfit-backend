package com.careerfit.recommend.dto;

import java.time.OffsetDateTime;

/** 추천 한 줄 (5-02). 추천 단위는 공고가 아니라 부문이라, 같은 공고의 부문 2개가 따로 나올 수 있다 */
public record RecommendationResponse(
        double score,
        String reason,
        PositionRef position,
        JobPostingRef jobPosting,
        CompanyRef company,
        OffsetDateTime createdAt
) {

    public record PositionRef(Long id, String name) {
    }

    public record JobPostingRef(Long id, String title, OffsetDateTime deadline) {
    }

    public record CompanyRef(Long id, String name) {
    }
}
