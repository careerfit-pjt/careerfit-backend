package com.careerfit.global.aiclient.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * AI 서버 POST /analyses/verdicts 요청 (6-02). 부문 요건 + 대표 이력서 줄.
 * aiclient 의 RestClient 는 스프링 설정(SNAKE_CASE)을 안 거치므로 칸 이름을 직접 적는다
 */
public record VerdictRequest(
        @JsonProperty("position_name") String positionName,
        List<Line> requirements,
        @JsonProperty("resume_items") List<Line> resumeItems
) {

    /** 요건 한 줄 또는 이력서 한 줄. type 은 각각 requirements.type, resume_items.type */
    public record Line(Long id, String type, String content) {
    }
}
