package com.careerfit.recommend.dto;

import java.math.BigDecimal;

/** 부문 하나의 예상 적합도 (4-03). score 는 0 ~ 100, 소수 둘째 자리 (recommendations.score 와 같은 모양) */
public record PositionScore(
        long positionId,
        BigDecimal score
) {

    /** 추천 최저 점수. 이 점수 이상만 recommendations 에 저장한다 */
    public static final BigDecimal MIN_RECOMMENDED = BigDecimal.valueOf(50);

    public boolean isRecommended() {
        return score.compareTo(MIN_RECOMMENDED) >= 0;
    }
}
