package com.careerfit.activity.dto;

import java.time.OffsetDateTime;

import com.careerfit.member.dto.StrictStringDeserializer;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.annotation.JsonDeserialize;

/** POST /applications. stage 를 안 보내면 planned */
public record ApplicationCreateRequest(
        @NotNull(message = "공고를 선택해 주세요.")
        Long jobPostingId,

        @Pattern(regexp = ApplicationCreateRequest.STAGES, message = ApplicationCreateRequest.STAGE_MESSAGE)
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String stage,

        @JsonDeserialize(using = StrictOffsetDateTimeDeserializer.class)
        OffsetDateTime nextEventAt
) {
    static final String STAGES = "planned|document|test|interview|passed|failed";
    static final String STAGE_MESSAGE = "단계는 planned, document, test, interview, passed, failed 중 하나여야 해요.";
}
