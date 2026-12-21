package com.careerfit.member.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record AlertSettingsRequest (
    Boolean alertEnabled,

    @Min(value = 0, message = "알림 기준 점수는 0~100 사이여야 해요.")
    @Max(value = 100, message = "알림 기준 점수는 0~100 사이여야 해요.")
    Integer alertMinScore
){
}
