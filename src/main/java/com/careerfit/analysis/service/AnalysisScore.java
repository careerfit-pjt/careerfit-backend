package com.careerfit.analysis.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;

/**
 * 판정 → 점수 (0 ~ 100, 소수 둘째 자리). LLM 이 아니라 코드가 계산해서 같은 판정이면 항상 같은 점수가 나온다.
 * 지금은 모든 요건을 똑같이 센다 (met 1, partial 0.5, unmet 0). analyses.score 가 NOT NULL 이라 6-02 에서도 필요하다.
 * 필수 · 우대 가중치는 6-03 에서 여기에 넣는다.
 */
final class AnalysisScore {

    private AnalysisScore() {
    }

    static BigDecimal of(List<Verdict> verdicts) {
        // 반 개 단위로 세면 정수로만 더할 수 있다 (met 2, partial 1)
        int halves = verdicts.stream().mapToInt(v -> switch (v.verdict()) {
            case "met" -> 2;
            case "partial" -> 1;
            default -> 0;
        }).sum();
        return BigDecimal.valueOf(halves * 100L)
                .divide(BigDecimal.valueOf(verdicts.size() * 2L), 2, RoundingMode.HALF_UP);
    }
}
