package com.careerfit.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.dto.ProfileResponse;
import com.careerfit.member.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 요청 · 응답 모양, 로그인 필요, JSON 형식 오류 확인. 서비스는 가짜로 바꿔 둔다 */
@WebMvcTest(ProfileController.class)
class ProfileControllerTest {

    private static final String VALID_BODY = """
            {"desired_roles":["84","92"],"desired_industries":[],"desired_regions":["101010"],
             "career_years":0,"graduation_date":"2027-02-01","education_level":"대졸",
             "employment_types":["정규직"],"skills":["Java","Spring"],"certificates":["정보처리기사"]}
            """;

    private static final ProfileResponse PROFILE = new ProfileResponse(List.of("84", "92"), List.of(),
            List.of("101010"), 0, LocalDate.of(2027, 2, 1), "대졸", List.of("정규직"), List.of("Java", "Spring"),
            List.of("정보처리기사"), true, 70, OffsetDateTime.parse("2026-12-21T10:00:00+09:00"));

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    ProfileService profileService;

    @Test
    void 저장하면_200과_명세의_Profile_모양으로_응답한다() throws Exception {
        given(profileService.save(eq(7L), any())).willReturn(PROFILE);

        putProfile(VALID_BODY, 7L)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.desired_roles[1]").value("92"))
                .andExpect(jsonPath("$.data.desired_industries").isEmpty())
                .andExpect(jsonPath("$.data.graduation_date").value("2027-02-01"))
                .andExpect(jsonPath("$.data.education_level").value("대졸"))
                .andExpect(jsonPath("$.data.alert_enabled").value(true))
                .andExpect(jsonPath("$.data.alert_min_score").value(70))
                .andExpect(jsonPath("$.data.updated_at").value("2026-12-21T10:00:00+09:00"));

        ArgumentCaptor<ProfileRequest> captor = ArgumentCaptor.forClass(ProfileRequest.class);
        verify(profileService).save(eq(7L), captor.capture());
        assertThat(captor.getValue()).isEqualTo(new ProfileRequest(List.of("84", "92"), List.of(), List.of("101010"),
                0, LocalDate.of(2027, 2, 1), "대졸", List.of("정규직"), List.of("Java", "Spring"), List.of("정보처리기사")));
    }

    @Test
    void 로그인하지_않으면_401() throws Exception {
        mvc.perform(put("/me/profile").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mvc.perform(get("/me/profile"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(profileService);
    }

    @Test
    void 배열에_숫자를_넣거나_날짜_형식이_틀리면_400() throws Exception {
        putProfile("""
                {"desired_roles":[84],"desired_regions":["101000"],"skills":["Java"]}
                """, 7L)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.desired_roles").value("입력값의 형식을 확인해 주세요."));
        putProfile("""
                {"desired_roles":["84"],"desired_regions":["101000"],"skills":["Java"],"graduation_date":"2027-13-01"}
                """, 7L)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.graduation_date").exists());

        verifyNoInteractions(profileService);
    }

    @Test
    void 값_검사에서_걸리면_칸별_문구와_400() throws Exception {
        given(profileService.save(eq(7L), any())).willThrow(new BusinessException(ErrorCode.VALIDATION_ERROR,
                Map.of("desired_roles", "3개까지 고를 수 있어요.")));

        putProfile(VALID_BODY, 7L)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.desired_roles").value("3개까지 고를 수 있어요."));
    }

    @Test
    void 조회는_200과_Profile() throws Exception {
        given(profileService.get(7L)).willReturn(PROFILE);

        mvc.perform(get("/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skills[0]").value("Java"))
                .andExpect(jsonPath("$.data.updated_at").value("2026-12-21T10:00:00+09:00"));
    }

    @Test
    void 폼을_안_끝냈으면_404_PROFILE_NOT_FOUND() throws Exception {
        given(profileService.get(7L)).willThrow(new BusinessException(ErrorCode.PROFILE_NOT_FOUND));

        mvc.perform(get("/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PROFILE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("가입 폼을 먼저 작성해 주세요."));
    }

    private ResultActions putProfile(String body, Long userId) throws Exception {
        return mvc.perform(put("/me/profile")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
