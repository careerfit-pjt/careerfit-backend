package com.careerfit.global.aiclient.dto;

import java.util.List;

import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.fasterxml.jackson.annotation.JsonProperty;

/** AI 서버 POST /analyses/interview-questions 요청 (6-03). 판정이 붙은 요건 + 대표 이력서 줄 */
public record InterviewQuestionRequest(
        @JsonProperty("position_name") String positionName,
        List<JudgedRequirement> requirements,
        @JsonProperty("resume_items") List<Line> resumeItems
) {

    public record JudgedRequirement(String type, String content, String verdict, String reason) {
    }
}
