package com.careerfit.analysis.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;

/**
 * 판정 → 점수 (0 ~ 100, 소수 둘째 자리) (6-03). LLM 이 아니라 코드가 계산해서 같은 판정이면 항상 같은 점수가 나온다.
 * 점수 = 채운 만큼(met 1, partial 0.5, unmet 0)의 가중 평균. 가중치는 필수 3 · 업무 2 · 우대 1.
 * 이력서로 알 수 없는 요건(checkable = false, 성격 · 근무 조건 등)은 세지 않는다.
 */
public final class AnalysisScore {

    private AnalysisScore() {
    }

    /** @param requirements 판정한 요건 (가중치를 정할 type 을 읽는다) */
    static BigDecimal of(List<Line> requirements, List<Verdict> verdicts) {
        Map<Long, String> types = requirements.stream().collect(Collectors.toMap(Line::id, Line::type));
        // 반 개 단위로 세면 정수로만 더할 수 있다 (met 2, partial 1)
        long halves = 0;
        long full = 0;
        for (Verdict v : verdicts) {
            if (!v.checkable()) {
                continue;
            }
            int weight = weight(types.get(v.requirementId()));
            halves += (long) weight * halves(v.verdict());
            full += weight * 2L;
        }
        // 모두 이력서로 알 수 없는 요건이면 맞는다고 볼 근거가 하나도 없다 (score 는 NOT NULL)
        if (full == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return BigDecimal.valueOf(halves * 100).divide(BigDecimal.valueOf(full), 2, RoundingMode.HALF_UP);
    }

    /** 요건 종류별 가중치. 예상 적합도(4-03)도 같은 값을 쓴다 */
    public static int weight(String type) {
        return switch (type) {
            case "required" -> 3;
            case "duty" -> 2;
            case "preferred" -> 1;
            default -> throw new IllegalStateException("모르는 요건 종류: " + type);
        };
    }

    private static int halves(String verdict) {
        return switch (verdict) {
            case "met" -> 2;
            case "partial" -> 1;
            case "unmet" -> 0;
            default -> throw new IllegalStateException("모르는 판정: " + verdict);
        };
    }
}
