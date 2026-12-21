package com.careerfit.posting.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** GET /companies/{id} 응답 (3-06). 공고는 열린 것 먼저, 그 안에서 최신순 */
public record CompanyDetailResponse(Long id, String name, String industry, List<CompanyPosting> postings) {

    public record CompanyPosting(Long id, String title, OffsetDateTime deadline, String closeType, String status) {
    }
}
