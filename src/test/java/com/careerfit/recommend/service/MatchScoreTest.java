package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.careerfit.recommend.service.MatchScore.RequirementSimilarity;
import org.junit.jupiter.api.Test;

class MatchScoreTest {

    @Test
    void 요건이_없으면_부문_점수만_쓴다() {
        assertThat(MatchScore.RESUME.of(0.50, List.of())).isEqualByComparingTo("50");
        assertThat(MatchScore.PROFILE.of(0.575, List.of())).isEqualByComparingTo("50");
    }

    @Test
    void 구간_밖은_0점과_100점이다() {
        assertThat(MatchScore.RESUME.of(0.40, List.of())).hasToString("0.00");
        assertThat(MatchScore.RESUME.of(-0.2, List.of())).hasToString("0.00");
        assertThat(MatchScore.RESUME.of(0.95, List.of())).hasToString("100.00");
    }

    @Test
    void 요건이_있으면_부문과_요건을_반씩_더한다() {
        // 부문 0.50 → 50점, 요건 0.54 → 100점
        assertThat(MatchScore.RESUME.of(0.50, List.of(new RequirementSimilarity("required", 0.54))))
                .isEqualByComparingTo("75");
        // 부문 0.50 → 50점, 요건 0.30 → 0점
        assertThat(MatchScore.RESUME.of(0.50, List.of(new RequirementSimilarity("required", 0.30))))
                .isEqualByComparingTo("25");
    }

    @Test
    void 필수_요건이_우대보다_점수에_많이_들어간다() {
        var requiredMatched = List.of(
                new RequirementSimilarity("required", 0.54), new RequirementSimilarity("preferred", 0.44));
        var preferredMatched = List.of(
                new RequirementSimilarity("required", 0.44), new RequirementSimilarity("preferred", 0.54));

        // 부문 0점. 요건 평균 0.515 → 75점, 0.465 → 25점
        assertThat(MatchScore.RESUME.of(0.40, requiredMatched)).isEqualByComparingTo("37.5");
        assertThat(MatchScore.RESUME.of(0.40, preferredMatched)).isEqualByComparingTo("12.5");
    }
}
