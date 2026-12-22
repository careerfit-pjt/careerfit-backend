package com.careerfit.global.aiclient.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/** AI 서버 POST /analyses/verdicts 응답의 data (6-02) */
public record VerdictResult(List<Verdict> items) {

    /**
     * 요건 하나의 판정 = analysis_items 한 줄.
     *
     * @param verdict      met / partial / unmet
     * @param resumeItemId 근거가 된 이력서 줄. 없으면 null
     * @param checkable    이력서로 확인할 수 있는 요건인지. false 면 점수에서 뺀다 (6-03)
     */
    public record Verdict(
            @JsonProperty("requirement_id") Long requirementId,
            String verdict,
            @JsonProperty("resume_item_id") Long resumeItemId,
            String reason,
            Boolean checkable
    ) {
    }
}
