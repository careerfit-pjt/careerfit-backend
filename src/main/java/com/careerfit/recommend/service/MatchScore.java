package com.careerfit.recommend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.careerfit.analysis.service.AnalysisScore;

/**
 * 좌표 유사도 → 예상 적합도 (0 ~ 100, 소수 둘째 자리) (4-03).
 * 부문 점수와 요건 점수를 반씩 더한다. 요건이 없는 부문(본문이 없는 공고)은 부문 점수만 쓴다.
 *
 * bge-m3 유사도는 관련이 없어도 0.4 안팎이고 잘 맞아도 0.6 안팎이라 그대로 백분율로 쓸 수 없다.
 * 그래서 "이만큼이면 0점, 이만큼이면 100점"인 구간을 정해 그 사이를 고르게 나눈다.
 * 구간은 공고 809건(부문 822개) × 가짜 이력서 24개로 정했다 (2026-12-22). 임베딩 모델이나 EmbeddingText 규칙을 바꾸면 다시 정해야 한다.
 * - 부문: 희망 직무가 다른 부문의 중간값 = 0점, 희망 직무가 같은 부문의 상위 1% 안팎 = 100점
 * - 요건: 본문이 있는 공고가 손해도 이득도 없게, 희망 직무가 같은 부문끼리 부문 점수와 비슷하게 퍼지도록
 */
enum MatchScore {

    /** 대표 이력서로 계산: 이력서 ↔ 부문, 이력서 줄 ↔ 요건 */
    RESUME(new Range(0.40, 0.60), new Range(0.44, 0.54)),

    /** 가입 폼으로 계산: 폼 ↔ 부문, 태그 ↔ 요건. 글자가 짧아 유사도 범위가 이력서와 다르다 */
    PROFILE(new Range(0.45, 0.70), new Range(0.38, 0.52));

    private final Range position;
    private final Range requirement;

    MatchScore(Range position, Range requirement) {
        this.position = position;
        this.requirement = requirement;
    }

    /**
     * @param positionSimilarity 회원 좌표와 부문 좌표의 유사도
     * @param requirements       이 부문의 요건마다 가장 비슷한 이력서 줄(또는 태그)과의 유사도. 요건이 없으면 빈 목록
     */
    BigDecimal of(double positionSimilarity, List<RequirementSimilarity> requirements) {
        double score = position.toScore(positionSimilarity);
        if (!requirements.isEmpty()) {
            score = (score + requirement.toScore(weightedAverage(requirements))) / 2;
        }
        return BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP);
    }

    /** 가중치는 자세히 분석 점수(6-03)와 같다: 필수 3 · 업무 2 · 우대 1 */
    private static double weightedAverage(List<RequirementSimilarity> requirements) {
        double sum = 0;
        int weights = 0;
        for (RequirementSimilarity r : requirements) {
            int weight = AnalysisScore.weight(r.type());
            sum += weight * r.similarity();
            weights += weight;
        }
        return sum / weights;
    }

    /** 요건 한 줄과 가장 비슷한 이력서 줄(또는 태그)의 유사도 */
    record RequirementSimilarity(String type, double similarity) {
    }

    private record Range(double zero, double full) {

        double toScore(double similarity) {
            return Math.clamp((similarity - zero) / (full - zero), 0.0, 1.0) * 100;
        }
    }
}
