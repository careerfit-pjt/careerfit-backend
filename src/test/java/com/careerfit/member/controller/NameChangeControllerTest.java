package com.careerfit.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.config.PasswordConfig;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserProfileRepository;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.member.service.MeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(MeController.class)
@Import({MeService.class, PasswordConfig.class})
class NameChangeControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    UserRepository users;

    @TestBean
    Clock clock;

    @MockitoBean
    UserProfileRepository profiles;

    static Clock clock() {
        return Clock.fixed(Instant.parse("2026-12-21T01:00:00Z"), ZoneOffset.UTC);
    }

    User hyoeun;
    String token;

    @BeforeEach
    void setUp() {
        hyoeun = new User("hyoeun@example.com", "최효은", "hash");
        ReflectionTestUtils.setField(hyoeun, "id", 12L);
        given(users.findById(12L)).willReturn(Optional.of(hyoeun));
        token = jwtProvider.issue(12L);
    }

    @Test
    void 이름을_바꾸면_200이고_바뀐_내_정보를_준다() throws Exception {
        given(users.hasProfile(12L)).willReturn(true);

        change("""
                {"name":"최효은2"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(12))
                .andExpect(jsonPath("$.data.name").value("최효은2"))
                .andExpect(jsonPath("$.data.email").value("hyoeun@example.com"))
                .andExpect(jsonPath("$.data.has_profile").value(true))
                .andExpect(jsonPath("$.data.password_hash").doesNotHaveJsonPath());

        assertThat(hyoeun.getName()).isEqualTo("최효은2");
    }

    @Test
    void 띄어쓰기가_있는_이름도_됨() throws Exception {
        change("""
                {"name":"John Smith"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("John Smith"));
    }

    @Test
    void 빈_이름은_400이고_이름은_그대로() throws Exception {
        change("""
                {"name":"   "}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.name").isString());

        assertThat(hyoeun.getName()).isEqualTo("최효은");
    }

    @Test
    void 이름이_255자를_넘으면_400() throws Exception {
        change("{\"name\":\"" + "가".repeat(256) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.name").isString());
    }

    @Test
    void 이름이_문자열이_아니면_400() throws Exception {
        change("""
                {"name":123}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.name").isString());
    }

    @Test
    void 토큰_없으면_401() throws Exception {
        mvc.perform(patch("/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"최효은2"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    private ResultActions change(String json) throws Exception {
        return mvc.perform(patch("/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
