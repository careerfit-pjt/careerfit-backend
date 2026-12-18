package com.careerfit.global.error;

import java.util.Map;

/**
 * 실패 응답 모양: {"error": {"code", "message", "details"}} (API 명세 공통 규칙)
 */
public record ErrorResponse(Body error) {

    public record Body(String code, String message, Map<String, Object> details) {
    }

    public static ErrorResponse of(ErrorCode code, Map<String, Object> details) {
        return new ErrorResponse(new Body(code.name(), code.getMessage(), details));
    }
}
