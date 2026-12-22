package com.careerfit.analysis.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.careerfit.analysis.dto.AnalysisSummaryResponse.PositionRef;
import com.careerfit.analysis.dto.AnalysisSummaryResponse.ResumeRef;

/** API 명세의 AnalysisDetail 모양 (6-03): 요약 + 요건별 판정 + 면접 질문 */
public record AnalysisDetailResponse(
        Long id,
        double score,
        PositionRef position,
        ResumeRef resume,
        long itemsCount,
        OffsetDateTime createdAt,
        List<Item> items,
        List<String> interviewQuestions
) {

    public static AnalysisDetailResponse of(AnalysisSummaryResponse summary, List<Item> items,
                                            List<String> interviewQuestions) {
        return new AnalysisDetailResponse(summary.id(), summary.score(), summary.position(), summary.resume(),
                summary.itemsCount(), summary.createdAt(), items, interviewQuestions);
    }

    /**
     * 요건 하나의 판정.
     *
     * @param checkable  이력서로 확인할 수 있는 요건인지. false 면 점수에 안 들어감
     * @param resumeItem 근거가 된 이력서 줄. 없으면 null
     */
    public record Item(String verdict, boolean checkable, RequirementRef requirement, ResumeItemRef resumeItem,
                       String reason) {
    }

    /** isActive 가 false 면 분석한 뒤에 공고가 바뀌어 숨긴 요건 */
    public record RequirementRef(Long id, String type, String content, boolean isActive) {
    }

    public record ResumeItemRef(Long id, String content) {
    }
}
