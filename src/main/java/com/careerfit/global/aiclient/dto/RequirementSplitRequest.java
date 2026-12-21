package com.careerfit.global.aiclient.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * AI 서버 POST /postings/requirements 요청 (3-02 요건 나누기).
 * AI 호출용 RestClient 는 스프링 JSON 설정(SNAKE_CASE)을 안 거치므로 칸 이름을 직접 적는다.
 */
public record RequirementSplitRequest(
        String title,
        @JsonProperty("raw_content") String rawContent
) {
}
