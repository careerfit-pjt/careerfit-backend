package com.careerfit.recommend.dto;

import java.util.List;

import com.careerfit.global.response.PageResponse.PageInfo;

/**
 * GET /recommendations 응답 (5-02): {"data": [...], "basis": {...}, "page": {...}}.
 * basis 는 어느 이력서 기준 점수인지. 가입 폼 기준이거나 추천이 없으면 null
 */
public record RecommendationPageResponse(
        List<RecommendationResponse> data,
        Basis basis,
        PageInfo page
) {

    public record Basis(Long resumeId, String title) {
    }
}
