package com.careerfit.global.aiclient.dto;

import java.util.List;

import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * AI 서버 POST /cover-letters/feedback 요청 (6-05). 부문 요건 + 이력서 줄 + 자소서.
 * 요건 · 이력서 줄은 6-02 와 같은 모양이다. 대표 이력서가 없으면 이력서 줄 대신 가입 폼 태그가 들어가고, 그때 id 는 null.
 * aiclient 의 RestClient 는 스프링 설정(SNAKE_CASE)을 안 거치므로 칸 이름을 직접 적는다
 */
public record FeedbackRequest(
        @JsonProperty("position_name") String positionName,
        List<Line> requirements,
        @JsonProperty("resume_items") List<Line> resumeItems,
        @JsonProperty("cover_letter") CoverLetterText coverLetter
) {

    public record CoverLetterText(String title, String content) {
    }
}
