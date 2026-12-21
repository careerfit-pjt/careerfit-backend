package com.careerfit.posting.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.careerfit.posting.dto.JobPostingSummaryResponse.CompanyRef;

/**
 * GET /job-postings/{id} 응답 (3-06).
 * positions: 숨긴 부문 · 요건은 빠진다. 아직 본문을 정리하지 않은 공고면 빈 목록.
 * my: 이 공고에 내가 한 것. 비로그인이면 null.
 */
public record JobPostingDetailResponse(
        Long id,
        String title,
        CompanyRef company,
        String url,
        String region,
        String career,
        OffsetDateTime deadline,
        String closeType,
        String status,
        List<PositionDetail> positions,
        My my
) {

    public record PositionDetail(Long id, String name, String location, Requirements requirements) {
    }

    /** 종류별로 묶은 요건. 없으면 빈 목록 */
    public record Requirements(List<Item> required, List<Item> preferred, List<Item> duty) {
    }

    public record Item(Long id, String content) {
    }

    public record My(boolean scrapped, Long applicationId, Long coverLetterId) {
    }
}
