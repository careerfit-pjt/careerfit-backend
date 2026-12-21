package com.careerfit.global.code;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EducationLevelTest {

    @Test
    void 학력무관이나_조건이_없으면_누구나_지원_가능() {
        assertThat(EducationLevel.HIGH_SCHOOL.meets("학력무관")).isTrue();
        assertThat(EducationLevel.HIGH_SCHOOL.meets(null)).isTrue();
        assertThat(EducationLevel.HIGH_SCHOOL.meets(" ")).isTrue();
    }

    @Test
    void 화살표가_붙으면_그_단계_이상이어야_한다() {
        assertThat(EducationLevel.BACHELOR.meets("대졸↑")).isTrue();
        assertThat(EducationLevel.MASTER.meets("대졸↑")).isTrue();
        assertThat(EducationLevel.JUNIOR_COLLEGE.meets("대졸↑")).isFalse();
        assertThat(EducationLevel.JUNIOR_COLLEGE.meets("초대졸↑")).isTrue();
        assertThat(EducationLevel.HIGH_SCHOOL.meets("초대졸↑")).isFalse();
        assertThat(EducationLevel.HIGH_SCHOOL.meets("고졸↑")).isTrue();
    }

    @Test
    void 모르는_조건_값은_거르지_않는다() {
        assertThat(EducationLevel.HIGH_SCHOOL.meets("320 원")).isTrue();
    }

    @Test
    void 코드로_찾는다() {
        assertThat(EducationLevel.fromCode("대졸")).contains(EducationLevel.BACHELOR);
        assertThat(EducationLevel.fromCode("bachelor")).isEmpty();
    }
}
