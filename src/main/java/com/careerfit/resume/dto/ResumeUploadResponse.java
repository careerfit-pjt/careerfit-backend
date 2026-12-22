package com.careerfit.resume.dto;

import java.time.OffsetDateTime;

/**
 * POST /resumes 응답 (2-08, 3-04). ResumeSummary 칸 + 줄 나누기 결과.
 * - parse_status: ok(줄을 나눔) | failed(못 나눔, 줄 0개 → 화면이 "직접 입력" 안내)
 * - parse_reason: failed 일 때만. unreadable(깨짐 · 암호), no_text(스캔), no_items(이력서 줄 없음),
 *   ai_unavailable(AI 서버 꺼짐 · 시간 초과 · 오류 → 나중에 다시 올리면 될 수 있음)
 */
public record ResumeUploadResponse(
        Long id,
        String title,
        String fileUrl,
        boolean isPrimary,
        long itemsCount,
        OffsetDateTime createdAt,
        boolean ocr,
        String parseStatus,
        String parseReason
) {

    public static ResumeUploadResponse of(ResumeSummaryResponse summary, String parseStatus, String parseReason) {
        return new ResumeUploadResponse(summary.id(), summary.title(), summary.fileUrl(), summary.isPrimary(),
                summary.itemsCount(), summary.createdAt(), summary.ocr(), parseStatus, parseReason);
    }
}
