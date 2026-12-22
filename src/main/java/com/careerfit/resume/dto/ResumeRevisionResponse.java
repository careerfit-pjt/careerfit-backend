package com.careerfit.resume.dto;

import java.time.OffsetDateTime;

/**
 * POST /resumes/{id}/revisions 응답 (3-05) = ResumeSummary + suggest_primary.
 * suggest_primary: 화면이 "새 버전을 대표로 바꿀까요?" 를 물어볼지. 대표는 서버가 바꾸지 않고,
 * 사용자가 고르면 화면이 PUT /me/primary-resume (2-09) 를 부른다.
 */
public record ResumeRevisionResponse(
        Long id,
        String title,
        String fileUrl,
        boolean isPrimary,
        long itemsCount,
        OffsetDateTime createdAt,
        boolean ocr,
        boolean suggestPrimary
) {

    public static ResumeRevisionResponse of(ResumeSummaryResponse summary, boolean suggestPrimary) {
        return new ResumeRevisionResponse(summary.id(), summary.title(), summary.fileUrl(), summary.isPrimary(),
                summary.itemsCount(), summary.createdAt(), summary.ocr(), suggestPrimary);
    }
}
