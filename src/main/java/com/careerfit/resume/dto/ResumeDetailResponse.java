package com.careerfit.resume.dto;

import java.util.List;

/** API 명세 GET /resumes/{id}: 이력서 상세 + 줄 (3-04). 줄은 적힌 순서(번호 순). ocr 은 ResumeSummary 와 같음 */
public record ResumeDetailResponse(
        Long id,
        String title,
        String fileUrl,
        boolean isPrimary,
        boolean ocr,
        List<ResumeItemResponse> items
) {

    public static ResumeDetailResponse of(ResumeSummaryResponse summary, List<ResumeItemResponse> items) {
        return new ResumeDetailResponse(summary.id(), summary.title(), summary.fileUrl(), summary.isPrimary(), summary.ocr(), items);
    }
}
