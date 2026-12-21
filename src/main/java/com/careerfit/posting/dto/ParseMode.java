package com.careerfit.posting.dto;

/**
 * 어떤 공고를 다시 정리할지 (3-03).
 * - PENDING: 새 공고 · 본문이 바뀐 공고 (parse_status = pending)
 * - ALL: 정리 규칙을 고친 뒤 전부 다시. 소형 모델 · LLM 이 고친 공고(model_ok · llm_fixed)는 건드리지 않는다
 */
public enum ParseMode {
    PENDING,
    ALL
}
