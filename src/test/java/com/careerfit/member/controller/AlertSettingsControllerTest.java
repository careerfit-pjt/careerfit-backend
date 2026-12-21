package com.careerfit.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.member.service.ProfileService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 DB 로 알림 설정 API 확인 (2-04) */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AlertSettingsControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    UserRepository users;

    @Autowired
    ProfileService profileService;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcTemplate jdbc;

    Long me;
    Long other;

    @BeforeEach
    void setUp() {
        me = users.saveAndFlush(new User("alert-me@test.careerfit", "최효은", "hash")).getId();
        other = users.saveAndFlush(new User("alert-other@test.careerfit", "박서준", "hash")).getId();
        profileService.save(me, form("Java"));   // 가입 폼을 끝낸 상태. 알림은 DB 기본값(켜짐, 70점)
        profileService.save(other, form("Java"));
        em.flush();
        em.clear();   // 기억해 둔 값 말고 DB 에서 새로 읽게
    }

    @Test
    void 둘_다_보내면_둘_다_바뀐다() throws Exception {
        change(me, "{\"alert_enabled\":false,\"alert_min_score\":85}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alert_enabled").value(false))
                .andExpect(jsonPath("$.data.alert_min_score").value(85));

        assertSaved(false, 85);
    }

    @Test
    void 점수만_보내면_켜짐은_그대로() throws Exception {
        change(me, "{\"alert_min_score\":80}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alert_enabled").value(true))
                .andExpect(jsonPath("$.data.alert_min_score").value(80));

        assertSaved(true, 80);
    }

    @Test
    void 끄기만_보내면_점수는_그대로() throws Exception {
        change(me, "{\"alert_enabled\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alert_enabled").value(false))
                .andExpect(jsonPath("$.data.alert_min_score").value(70));

        assertSaved(false, 70);
    }

    @Test
    void 점수는_0과_100까지_된다() throws Exception {
        change(me, "{\"alert_min_score\":0}").andExpect(status().isOk());
        change(me, "{\"alert_min_score\":100}").andExpect(status().isOk());

        assertSaved(true, 100);
    }

    @Test
    void 껐다가_다시_켤_수_있고_점수는_유지된다() throws Exception {
        change(me, "{\"alert_enabled\":false,\"alert_min_score\":90}").andExpect(status().isOk());
        change(me, "{\"alert_enabled\":true}").andExpect(status().isOk());

        assertSaved(true, 90);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"alert_enabled\":null,\"alert_min_score\":null}"})
    void 아무것도_안_보내거나_null이면_그대로(String body) throws Exception {
        change(me, "{\"alert_enabled\":false,\"alert_min_score\":85}").andExpect(status().isOk());

        change(me, body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alert_enabled").value(false))
                .andExpect(jsonPath("$.data.alert_min_score").value(85));

        assertSaved(false, 85);
    }

    // 잘못된 값

    @ParameterizedTest
    @ValueSource(strings = {"-1", "101", "-2147483648", "2147483647", "\"abc\"", "true", "[]", "{}"})
    void 점수가_틀리면_400이고_같이_보낸_끄기도_저장_안_된다(String score) throws Exception {
        change(me, "{\"alert_enabled\":false,\"alert_min_score\":" + score + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.alert_min_score").isString());

        assertSaved(true, 70);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"yes\"", "[]", "{}"})
    void 켜짐_값이_틀리면_400이고_같이_보낸_점수도_저장_안_된다(String enabled) throws Exception {
        change(me, "{\"alert_min_score\":80,\"alert_enabled\":" + enabled + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.alert_enabled").isString());

        assertSaved(true, 70);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{\"alert_min_score\":", "{\"alert_min_score\":99999999999}"})
    void 본문이_깨졌거나_숫자가_너무_크면_500이_아니라_400(String body) throws Exception {
        change(me, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        assertSaved(true, 70);
    }

    // 다른 데이터에 영향이 없는지

    @Test
    void 남의_알림_설정은_안_바뀐다() throws Exception {
        change(me, "{\"alert_enabled\":false,\"alert_min_score\":95}").andExpect(status().isOk());

        assertSaved(me, false, 95);
        assertSaved(other, true, 70);
    }

    @Test
    void 가입_폼_내용과_updated_at은_안_바뀐다() throws Exception {
        // 진짜 옛날에 쓴 폼처럼 만들어서, 지금 시각으로 바뀌면 바로 티가 나게
        jdbc.update("UPDATE user_profiles SET updated_at = '2026-01-01T00:00:00Z' WHERE user_id = ?", me);
        String before = formRow();

        change(me, "{\"alert_enabled\":false,\"alert_min_score\":95}").andExpect(status().isOk());

        assertSaved(false, 95);
        assertThat(formRow()).isEqualTo(before);
    }

    @Test
    void 가입_폼을_다시_저장해도_알림_설정은_남는다() throws Exception {
        change(me, "{\"alert_enabled\":false,\"alert_min_score\":95}").andExpect(status().isOk());
        em.flush();
        em.clear();

        profileService.save(me, form("Spring"));

        assertSaved(false, 95);
        assertThat(formRow()).contains("Spring");
    }

    // 못 바꾸는 사람

    @Test
    void 가입_폼을_안_끝냈으면_409() throws Exception {
        Long noProfile = users.saveAndFlush(new User("alert-no-profile@test.careerfit", "김지원", "hash")).getId();

        change(noProfile, "{\"alert_enabled\":false}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PROFILE_REQUIRED"));
    }

    @Test
    void 없는_회원이면_401() throws Exception {
        change(Long.MAX_VALUE, "{\"alert_enabled\":false}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 탈퇴한_회원이면_409가_아니라_401() throws Exception {
        jdbc.update("DELETE FROM users WHERE id = ?", me);   // 가입 폼 줄도 같이 지워짐 (cascade)

        change(me, "{\"alert_enabled\":false}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 토큰이_없으면_401이고_안_바뀐다() throws Exception {
        mvc.perform(patch("/me/alert-settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alert_enabled\":false}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        assertSaved(true, 70);
    }

    // 보조 함수

    private static ProfileRequest form(String skill) {
        return new ProfileRequest(List.of("84"), null, List.of("101010"), 0, null, "대졸", null,
                List.of(skill), null);
    }

    private ResultActions change(Long userId, String body) throws Exception {
        return mvc.perform(patch("/me/alert-settings")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void assertSaved(boolean enabled, int minScore) {
        assertSaved(me, enabled, minScore);
    }

    /** 응답이 아니라 DB 에 실제로 저장된 값을 확인 */
    private void assertSaved(Long userId, boolean enabled, int minScore) {
        em.flush();
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT alert_enabled, alert_min_score FROM user_profiles WHERE user_id = ?", userId);
        assertThat(row).containsEntry("alert_enabled", enabled).containsEntry("alert_min_score", minScore);
    }

    /** 알림 두 칸을 뺀 나머지 줄 전체 */
    private String formRow() {
        em.flush();
        return jdbc.queryForObject("""
                SELECT (to_jsonb(p) - 'alert_enabled' - 'alert_min_score')::text
                FROM user_profiles p WHERE user_id = ?
                """, String.class, me);
    }
}
