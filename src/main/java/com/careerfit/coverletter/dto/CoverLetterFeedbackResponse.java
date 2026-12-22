package com.careerfit.coverletter.dto;

import java.time.Instant;
import java.time.OffsetDateTime;

/**
 * POST /cover-letters/{id}/feedback 응답 (6-05).
 * resume_id 는 첨삭에 쓴 대표 이력서. 대표 이력서 대신 가입 폼 태그를 썼으면 null
 */
public record CoverLetterFeedbackResponse(
        String feedback,
        OffsetDateTime feedbackAt,
        PositionRef position,
        Long resumeId
) {

    public record PositionRef(Long id, String name) {
    }

    public static CoverLetterFeedbackResponse of(String feedback, Instant feedbackAt, PositionRef position,
                                                 Long resumeId) {
        return new CoverLetterFeedbackResponse(feedback, CoverLetterResponse.toSeoul(feedbackAt), position, resumeId);
    }
}
