package com.careerfit.global.response;

/**
 * 성공 응답 모양: {"data": ...} (API 명세 공통 규칙)
 */
public record ApiResponse<T>(T data) {

    public static <T> ApiResponse<T> of(T data) {
        return new ApiResponse<>(data);
    }
}
