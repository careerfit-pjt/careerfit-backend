package com.careerfit.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
import org.junit.jupiter.api.Test;

class AnalysisScoreTest {

    @Test
    void 전부_met이면_100_전부_unmet이면_0() {
        assertThat(AnalysisScore.of(verdicts("met", "met"))).isEqualByComparingTo("100");
        assertThat(AnalysisScore.of(verdicts("unmet", "unmet"))).isEqualByComparingTo("0");
    }

    @Test
    void partial은_반만_센다() {
        assertThat(AnalysisScore.of(verdicts("met", "partial", "unmet", "unmet"))).isEqualByComparingTo("37.5");
    }

    @Test
    void 나누어떨어지지_않으면_소수_둘째_자리까지_반올림() {
        assertThat(AnalysisScore.of(verdicts("met", "met", "unmet"))).isEqualByComparingTo("66.67");
    }

    @Test
    void 판정_순서가_달라도_같은_점수() {
        assertThat(AnalysisScore.of(verdicts("met", "partial", "unmet")))
                .isEqualTo(AnalysisScore.of(verdicts("unmet", "met", "partial")));
    }

    private static List<Verdict> verdicts(String... values) {
        return Arrays.stream(values).map(v -> new Verdict(1L, v, null, "이유")).toList();
    }
}
