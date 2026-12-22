package com.careerfit.analysis.dto;

import java.time.OffsetDateTime;

/** API 명세의 AnalysisSummary 모양 (6-02). 시각은 +09:00 으로 내보낸다 */
public record AnalysisSummaryResponse(
        Long id,
        double score,
        PositionRef position,
        ResumeRef resume,
        long itemsCount,
        OffsetDateTime createdAt
) {

    public record PositionRef(Long id, String name) {
    }

    public record ResumeRef(Long id, String title) {
    }
}
