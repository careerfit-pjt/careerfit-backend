package com.careerfit.global.code;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * 회원 최종 학력 (user_profiles.education_level). 순서가 곧 높낮이다 (고졸 < 초대졸 < 대졸 < 석사 < 박사).
 * code 는 education.json 과 같다.
 *
 * 공고 데이터의 학력 조건(education_code)은 '대졸↑', '학력무관' 같은 이름이라
 * meets() 로 "이 학력이면 지원 가능한지"를 비교한다 (추천 · 매칭에서 쓰기 위해 2-07에서 정의).
 */
public enum EducationLevel {

    HIGH_SCHOOL("고졸"),
    JUNIOR_COLLEGE("초대졸"),
    BACHELOR("대졸"),
    MASTER("석사"),
    DOCTOR("박사");

    private static final String ANY = "학력무관";
    private static final String OR_HIGHER = "↑";

    private final String code;

    EducationLevel(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static Optional<EducationLevel> fromCode(String code) {
        return Arrays.stream(values()).filter(level -> level.code.equals(code)).findFirst();
    }

    /**
     * 공고 학력 조건을 이 학력이 채우는지.
     * 조건이 없거나 '학력무관'이면 true. '대졸↑' 처럼 ↑ 가 붙으면 그 단계 이상이면 true.
     * 데이터에 없는 모르는 값은 걸러내지 않도록 true (공고를 잘못 빼는 것보다 낫다).
     */
    public boolean meets(String postingEducation) {
        if (postingEducation == null || postingEducation.isBlank() || ANY.equals(postingEducation.trim())) {
            return true;
        }
        String required = postingEducation.trim();
        if (required.endsWith(OR_HIGHER)) {
            required = required.substring(0, required.length() - OR_HIGHER.length());
        }
        return fromCode(required)
                .map(requiredLevel -> compareTo(requiredLevel) >= 0)
                .orElse(true);
    }

    /**
     * 이 학력으로는 지원할 수 없는 공고 학력 조건 값 전부 (4-03). 고졸이면 [초대졸, 초대졸↑, 대졸, 대졸↑, ...].
     * SQL 에서 meets() 와 같은 규칙으로 거를 때 쓴다: 여기 없는 값(학력무관 · 모르는 값)은 통과
     */
    public List<String> unmetConditions() {
        return Arrays.stream(values())
                .filter(level -> compareTo(level) < 0)
                .flatMap(level -> Stream.of(level.code, level.code + OR_HIGHER))
                .toList();
    }
}
