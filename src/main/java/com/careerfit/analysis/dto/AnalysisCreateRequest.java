package com.careerfit.analysis.dto;

import jakarta.validation.constraints.NotNull;

/** POST /analyses 요청 (6-02). 이력서는 받지 않고 서버가 대표 이력서로 채운다 */
public record AnalysisCreateRequest(
        @NotNull(message = "분석할 모집 부문을 골라 주세요.")
        Long positionId
) {
}
