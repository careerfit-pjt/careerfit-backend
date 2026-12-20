package com.careerfit.resume.dto;

import jakarta.validation.constraints.NotNull;

/** PUT /me/primary-resume 요청 (2-09) */
public record PrimaryResumeRequest(
        @NotNull(message = "대표로 할 이력서를 골라 주세요.")
        Long resumeId
) {
}
