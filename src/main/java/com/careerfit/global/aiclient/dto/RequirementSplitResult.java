package com.careerfit.global.aiclient.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * AI 서버 POST /postings/requirements 응답의 data.
 * parse_status 는 rule_ok / failed, failed 여도 공고 제목으로 부문 1개는 온다.
 */
public record RequirementSplitResult(
        @JsonProperty("parse_status") String parseStatus,
        String reason,
        List<PositionResult> positions
) {

    /** 부문 하나. location 이 없으면 백엔드가 공고 region 을 쓴다 */
    public record PositionResult(
            String name,
            String location,
            List<String> warnings,
            List<RequirementResult> requirements
    ) {
    }

    /** 요건 한 줄. type = duty / required / preferred */
    public record RequirementResult(
            String type,
            String content
    ) {
    }
}
