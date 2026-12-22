package com.careerfit.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
import org.junit.jupiter.api.Test;

/** 점수 규칙 (6-03): 필수 3 · 업무 2 · 우대 1, met 1 · partial 0.5 · unmet 0 */
class AnalysisScoreTest {

    @Test
    void 전부_met이면_100_전부_unmet이면_0() {
        assertThat(score("required met", "duty met", "preferred met")).isEqualByComparingTo("100");
        assertThat(score("required unmet", "duty unmet", "preferred unmet")).isEqualByComparingTo("0");
    }

    @Test
    void 필수_3_업무_2_우대_1로_센다() {
        // 전체 6 중에서 채운 만큼
        assertThat(score("required met", "duty unmet", "preferred unmet")).isEqualByComparingTo("50");
        assertThat(score("required unmet", "duty met", "preferred unmet")).isEqualByComparingTo("33.33");
        assertThat(score("required unmet", "duty unmet", "preferred met")).isEqualByComparingTo("16.67");
    }

    @Test
    void partial은_반만_센다() {
        assertThat(score("required partial", "duty met", "preferred unmet")).isEqualByComparingTo("58.33");   // 3.5 / 6
    }

    @Test
    void 이력서로_알_수_없는_요건은_세지_않는다() {
        assertThat(score("required met", "required uncheckable", "preferred unmet"))
                .isEqualTo(score("required met", "preferred unmet"))
                .isEqualByComparingTo("75");
    }

    @Test
    void 모두_이력서로_알_수_없으면_0() {
        assertThat(score("required uncheckable", "preferred uncheckable")).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void 같은_판정이면_순서와_상관없이_항상_같은_점수() {
        List<String> rows = new ArrayList<>(List.of("required met", "required partial", "duty unmet", "duty met",
                "preferred partial", "preferred uncheckable", "required unmet"));
        BigDecimal expected = score(rows.toArray(String[]::new));
        for (int i = 0; i < 50; i++) {
            Collections.shuffle(rows);
            assertThat(score(rows.toArray(String[]::new))).isEqualTo(expected);
        }
    }

    /** "요건종류 판정" 목록의 점수. uncheckable = 이력서로 알 수 없어서 unmet */
    private static BigDecimal score(String... rows) {
        List<Line> requirements = new ArrayList<>();
        List<Verdict> verdicts = new ArrayList<>();
        for (String[] row : Arrays.stream(rows).map(r -> r.split(" ")).toList()) {
            long id = requirements.size() + 1L;
            boolean checkable = !row[1].equals("uncheckable");
            requirements.add(new Line(id, row[0], "요건 " + id));
            verdicts.add(new Verdict(id, checkable ? row[1] : "unmet", null, "이유", checkable));
        }
        return AnalysisScore.of(requirements, verdicts);
    }
}
