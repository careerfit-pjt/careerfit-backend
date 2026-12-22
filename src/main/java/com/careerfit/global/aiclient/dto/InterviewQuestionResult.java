package com.careerfit.global.aiclient.dto;

import java.util.List;

/** AI 서버 POST /analyses/interview-questions 응답의 data (6-03) */
public record InterviewQuestionResult(List<String> questions) {
}
