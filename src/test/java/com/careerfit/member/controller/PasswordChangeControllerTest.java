package com.careerfit.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(MeController.class)
@Import({MeService.class, PasswordConfig.class})
class PasswordChangeControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-21T01:00:00Z");
    private static final String OLD = "careerfit123!";
    private static final String NEW = "newpassword456!";

    @Autowired
    MockMvc mvc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    UserRepository users;

    @TestBean
    Clock clock;

    @MockitoBean
    UserProfileRepository profiles;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    User hyoeun;
    String token;

    @BeforeEach
    void setUp() {
        hyoeun = new User("hyoeun@example.com", "최효은", passwordEncoder.encode(OLD));
        ReflectionTestUtils.setField(hyoeun, "id", 12L);
        given(users.findById(12L)).willReturn(Optional.of(hyoeun));
        token = jwtProvider.issue(12L);
    }

    @Test
    void 비밀번호를_바꾸면_204이고_새_비밀번호로_바뀐다() throws Exception {
        change(OLD, NEW)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(passwordEncoder.matches(NEW, hyoeun.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(OLD, hyoeun.getPasswordHash())).isFalse();
        assertThat(hyoeun.getPasswordUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void 현재_비밀번호가_틀리면_400이고_비밀번호는_그대로() throws Exception {
        String before = hyoeun.getPasswordHash();

        change("wrong-password", NEW)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("WRONG_CURRENT_PASSWORD"));

        assertThat(hyoeun.getPasswordHash()).isEqualTo(before);
    }

    @Test
    void 새_비밀번호가_8자보다_짧으면_400() throws Exception {
        change(OLD, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.new_password").isString());
    }

    @Test
    void 새_비밀번호가_72바이트를_넘으면_400() throws Exception {
        change(OLD, "가".repeat(25))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.new_password").isString());
    }

    @Test
    void 칸이_비면_칸별_메시지와_400() throws Exception {
        send("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.current_password").isString())
                .andExpect(jsonPath("$.error.details.new_password").isString());
    }

    @Test
    void 토큰이_없으면_401() throws Exception {
        mvc.perform(put("/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(OLD, NEW)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    private ResultActions change(String current, String next) throws Exception {
        return send(body(current, next));
    }

    private ResultActions send(String json) throws Exception {
        return mvc.perform(put("/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private static String body(String current, String next) {
        return """
                {"current_password":"%s","new_password":"%s"}
                """.formatted(current, next);
    }
}
