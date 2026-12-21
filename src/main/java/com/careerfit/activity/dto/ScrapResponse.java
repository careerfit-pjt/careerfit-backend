package com.careerfit.activity.dto;

import java.time.OffsetDateTime;

/**
 * API 명세의 Scrap 모양 (스크랩 목록 한 줄): {"job_posting": PostingRef, "created_at"}.
 * 시각은 +09:00 으로 내보낸다.
 */
public record ScrapResponse(
        PostingRef jobPosting,
        OffsetDateTime createdAt
) {

    /**
     * 명세의 PostingRef: 공고 번호 · 제목 · 마감일 · 상태 · 기업.
     * status 가 closed 면 화면이 회색 카드로 보여 준다.
     */
    public record PostingRef(Long id, String title, OffsetDateTime deadline, String status, CompanyRef company) {
    }

    /** 명세의 Ref 모양: {"id", "name"} */
    public record CompanyRef(Long id, String name) {
    }
}
