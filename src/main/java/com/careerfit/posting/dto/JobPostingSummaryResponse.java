package com.careerfit.posting.dto;

import java.time.OffsetDateTime;

/**
 * API 명세의 PostingSummary 모양 (공고 목록 한 줄).
 * close_type 은 명세 코드 '1'~'4' (1 접수 마감일 / 2 채용시 / 3 상시 / 4 수시).
 * deadline 은 close_type 이 1일 때만 값이 있다. 시각은 +09:00 으로 내보낸다.
 * is_scrapped: 로그인한 회원이 스크랩했으면 true, 비로그인이면 항상 false.
 */
public record JobPostingSummaryResponse(
        Long id,
        String title,
        CompanyRef company,
        String region,
        String career,
        OffsetDateTime deadline,
        String closeType,
        String status,
        boolean isScrapped
) {

    /** 명세의 Ref 모양: {"id", "name"} */
    public record CompanyRef(Long id, String name) {
    }
}
