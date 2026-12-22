package com.careerfit.global.aiclient.dto;

/**
 * AI 서버 성공 응답 모양: {"data": ...} (백엔드 ApiResponse 와 같음)
 */
public record AiResponse<T>(T data) {
}
