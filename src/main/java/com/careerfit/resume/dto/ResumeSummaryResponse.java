package com.careerfit.resume.dto;

import java.time.OffsetDateTime;

/**
 * API 명세 ResumeSummary.
 * is_primary 는 DB 칸이 아니라 users.primary_resume_id 와 비교해서 붙이고, items_count 는 resume_items 줄 수 (3-04가 채움).
 * ocr: 스캔본을 OCR 로 읽은 이력서면 true → 화면이 "틀린 글자가 있을 수 있어요" 안내 (V5).
 */
public record ResumeSummaryResponse(
        Long id,
        String title,
        String fileUrl,
        boolean isPrimary,
        long itemsCount,
        OffsetDateTime createdAt,
        boolean ocr
) {
}
