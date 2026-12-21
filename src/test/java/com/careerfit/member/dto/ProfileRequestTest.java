package com.careerfit.member.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import com.careerfit.global.code.CodeTable;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/** 가입 폼 값 검사 · 정리 (실제 코드표 파일 사용) */
class ProfileRequestTest {

    private static final CodeTable CODES = new CodeTable(JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .build());

    @Test
    void 필수_칸만_보내면_선택_칸은_비우고_경력은_0() {
        ProfileForm form = request(List.of("84"), List.of("101000"), List.of("Java")).toForm(CODES);

        assertThat(form).isEqualTo(new ProfileForm(List.of("84"), List.of(), List.of("101000"), 0, null, null,
                List.of(), List.of("Java"), List.of()));
    }

    @Test
    void 모든_칸을_보내면_그대로_담는다() {
        ProfileRequest request = new ProfileRequest(List.of("84", "92"), List.of("301"), List.of("101010", "102000"),
                2, LocalDate.of(2027, 2, 1), "대졸", List.of("정규직", "인턴직"), List.of("Java", "Spring"),
                List.of("정보처리기사"));

        assertThat(request.toForm(CODES)).isEqualTo(new ProfileForm(List.of("84", "92"), List.of("301"),
                List.of("101010", "102000"), 2, LocalDate.of(2027, 2, 1), "대졸", List.of("정규직", "인턴직"),
                List.of("Java", "Spring"), List.of("정보처리기사")));
    }

    @Test
    void 앞뒤_공백을_지우고_중복을_뺀다() {
        ProfileForm form = request(List.of(" 84", "84 ", "92"), List.of("101000"), List.of("Java", " Java", "SQL"))
                .toForm(CODES);

        assertThat(form.desiredRoles()).containsExactly("84", "92");
        assertThat(form.skills()).containsExactly("Java", "SQL");
    }

    @Test
    void 필수_칸이_없으면_칸별로_모두_알려준다() {
        assertThat(errors(new ProfileRequest(null, null, List.of(), null, null, null, null, null, null)))
                .containsOnlyKeys("desired_roles", "desired_regions", "skills")
                .containsEntry("desired_roles", "1개 이상 골라 주세요.");
    }

    @Test
    void 희망_직무는_3개까지() {
        assertThat(errors(request(List.of("84", "87", "92", "235"), List.of("101000"), List.of("Java"))))
                .containsEntry("desired_roles", "3개까지 고를 수 있어요.");
    }

    @Test
    void 중복을_빼고_3개면_통과() {
        assertThat(request(List.of("84", "87", "92", "84"), List.of("101000"), List.of("Java")).toForm(CODES)
                .desiredRoles()).containsExactly("84", "87", "92");
    }

    @Test
    void 코드표에_없는_코드는_400() {
        ProfileRequest request = new ProfileRequest(List.of("84", "99999"), List.of("1"), List.of("211200"), 0, null,
                "bachelor", List.of("1"), List.of("Java"), null);

        assertThat(errors(request))
                .containsEntry("desired_roles", "코드표에 없는 값이 있어요: 99999")
                .containsEntry("desired_industries", "코드표에 없는 값이 있어요: 1")
                .containsEntry("desired_regions", "코드표에 없는 값이 있어요: 211200")
                .containsEntry("employment_types", "코드표에 없는 값이 있어요: 1")
                .containsKey("education_level");
    }

    @Test
    void 빈_항목이나_null_항목은_400() {
        assertThat(errors(request(List.of("84", " "), List.of("101000"), Arrays.asList("Java", null))))
                .containsEntry("desired_roles", "빈 값은 넣을 수 없어요.")
                .containsEntry("skills", "빈 값은 넣을 수 없어요.");
    }

    @Test
    void 경력_연수_범위와_태그_길이_개수() {
        ProfileRequest request = new ProfileRequest(List.of("84"), null, List.of("101000"), -1, null, null, null,
                List.of("가".repeat(51)), IntStream.rangeClosed(1, 31).mapToObj(i -> "자격" + i).toList());

        assertThat(errors(request))
                .containsKey("career_years")
                .containsEntry("skills", "태그 하나는 50자까지 넣을 수 있어요.")
                .containsEntry("certificates", "30개까지 고를 수 있어요.");
    }

    @Test
    void 태그에_제어_문자가_있으면_400() {
        ProfileRequest request = new ProfileRequest(List.of("84"), null, List.of("101000"), null, null, null, null,
                List.of("Ja\u0000va"), List.of("정보처리\n기사"));

        assertThat(errors(request))
                .containsEntry("skills", "태그에 쓸 수 없는 문자가 있어요.")
                .containsEntry("certificates", "태그에 쓸 수 없는 문자가 있어요.");
    }

    private static ProfileRequest request(List<String> roles, List<String> regions, List<String> skills) {
        return new ProfileRequest(roles, null, regions, null, null, null, null, skills, null);
    }

    private static Map<String, Object> errors(ProfileRequest request) {
        BusinessException e = (BusinessException) catchThrowable(() -> request.toForm(CODES));
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
        return e.getDetails();
    }
}
