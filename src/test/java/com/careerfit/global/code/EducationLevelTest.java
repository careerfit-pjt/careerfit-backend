package com.careerfit.global.code;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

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

    @Test
    void 지원할_수_없는_조건_목록은_meets_와_같은_규칙이다() {
        assertThat(EducationLevel.BACHELOR.unmetConditions()).containsExactly("석사", "석사↑", "박사", "박사↑");
        assertThat(EducationLevel.DOCTOR.unmetConditions()).isEmpty();
        for (EducationLevel level : EducationLevel.values()) {
            for (String condition : List.of("고졸↑", "초대졸↑", "대졸↑", "대졸", "석사↑", "박사↑", "학력무관", "320 원")) {
                assertThat(level.unmetConditions().contains(condition)).isEqualTo(!level.meets(condition));
            }
        }
    }
}
