package com.careerfit.posting.dto;

/**
 * 기업 목록 한 줄 (3-06 기업 탐색).
 * industry: 사람인이 업종을 안 준 기업이 많아서(로컬 수집 583곳 중 48곳만 있음) 없으면 null.
 * open_count: 지금 채용 중(status = open)인 공고 수.
 */
public record CompanySummaryResponse(Long id, String name, String industry, long openCount) {
}
