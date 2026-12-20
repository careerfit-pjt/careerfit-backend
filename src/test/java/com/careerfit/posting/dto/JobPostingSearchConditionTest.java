package com.careerfit.posting.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.posting.dto.JobPostingSearchCondition.Career;
import com.careerfit.posting.dto.JobPostingSearchCondition.Sort;
import com.careerfit.posting.dto.JobPostingSearchCondition.StatusFilter;
import org.junit.jupiter.api.Test;

class JobPostingSearchConditionTest {

    @Test
    void 값을_안_보내면_기본값_open_latest() {
        JobPostingSearchCondition condition = JobPostingSearchCondition.of(null, " ", 1, 20);

        assertThat(condition.status()).isEqualTo(StatusFilter.OPEN);
        assertThat(condition.sort()).isEqualTo(Sort.LATEST);
        assertThat(condition.career()).isEqualTo(Career.ANY);
        assertThat(condition.q()).isNull();
        assertThat(condition.regions()).isEmpty();
    }

    @Test
    void 검색어_앞뒤_공백과_배열의_빈_값_중복을_정리한다() {
        JobPostingSearchCondition condition = JobPostingSearchCondition.of(
                "  백엔드 ", Arrays.asList("101000", " ", null, "101000", " 102000"), List.of(), "exp",
                null, null, null, 1, 20);

        assertThat(condition.q()).isEqualTo("백엔드");
        assertThat(condition.regions()).containsExactly("101000", "102000");
        assertThat(condition.roles()).isEmpty();
        assertThat(condition.jobTypes()).isEmpty();
        assertThat(condition.career()).isEqualTo(Career.EXP);
    }

    @Test
    void 명세의_소문자_값을_읽는다() {
        JobPostingSearchCondition condition = JobPostingSearchCondition.of("all", "deadline", 2, 50);

        assertThat(condition.status()).isEqualTo(StatusFilter.ALL);
        assertThat(condition.sort()).isEqualTo(Sort.DEADLINE);
        assertThat(condition.size()).isEqualTo(50);
    }

    @Test
    void offset은_page가_1부터_시작한다고_보고_계산한다() {
        assertThat(JobPostingSearchCondition.of(null, null, 1, 20).offset()).isZero();
        assertThat(JobPostingSearchCondition.of(null, null, 3, 20).offset()).isEqualTo(40);
    }

    @Test
    void 틀린_값은_한_번에_모두_모아서_400() {
        assertThatThrownBy(() -> JobPostingSearchCondition.of(
                "가".repeat(101), null, null, "senior", null, "OPEN", "popular", 0, 51))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> {
                    BusinessException be = (BusinessException) e;
                    assertThat(be.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(be.getDetails()).containsOnlyKeys("q", "career", "status", "sort", "page", "size");
                });
    }
}
