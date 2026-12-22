package com.careerfit.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import com.careerfit.global.auth.JwtProperties;
import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.config.PasswordConfig;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserProfileRepository;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.member.service.AuthService;
import com.careerfit.member.service.MeService;
import com.jayway.jsonpath.JsonPath;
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

@WebMvcTest({AuthController.class, MeController.class})
@Import({AuthService.class, MeService.class, PasswordConfig.class})
class AuthControllerTest {

    private static final String VALID_LOGIN = """
            {"email":"jiwon@example.com","password":"careerfit123!"}
            """;
    private static final String INVALID_CREDENTIALS_BODY = """
            {"error":{"code":"INVALID_CREDENTIALS","message":"이메일 또는 비밀번호가 틀렸어요.","details":null}}
            """;

    @Autowired
    MockMvc mvc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    UserRepository users;

    @MockitoBean
    UserProfileRepository profiles;

    /** 지금 시각을 고정 (last_login_at · 토큰 만료 확인용) */
    private static final Instant NOW = Instant.parse("2026-12-17T01:00:00Z");

    @TestBean
    Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    User jiwon;

    @BeforeEach
    void setUp() {
        jiwon = new User("jiwon@example.com", "김지원", passwordEncoder.encode("careerfit123!"));
        ReflectionTestUtils.setField(jiwon, "id", 12L);
        ReflectionTestUtils.setField(jiwon, "createdAt", Instant.parse("2026-12-16T03:00:00Z"));
        given(users.findByEmail("jiwon@example.com")).willReturn(Optional.of(jiwon));
        given(users.findById(12L)).willReturn(Optional.of(jiwon));
    }

    // ───────── 로그인 ─────────

    @Test
    void 로그인하면_토큰과_회원_정보를_주고_last_login_at을_갱신한다() throws Exception {
        given(users.hasProfile(12L)).willReturn(true);

        String body = login(VALID_LOGIN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.access_token").isString())
                .andExpect(jsonPath("$.data.token_type").value("Bearer"))
                .andExpect(jsonPath("$.data.expires_in").value(86400))   // 하루
                .andExpect(jsonPath("$.data.user.id").value(12))
                .andExpect(jsonPath("$.data.user.email").value("jiwon@example.com"))
                .andExpect(jsonPath("$.data.user.has_profile").value(true))
                .andExpect(jsonPath("$.data.user.last_login_at").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.user.created_at").value("2026-12-16T12:00:00+09:00"))
                .andExpect(jsonPath("$.data.user.password").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.user.password_hash").doesNotHaveJsonPath())
                .andReturn().getResponse().getContentAsString();

        assertThat(jiwon.getLastLoginAt()).isEqualTo(NOW);
        String token = JsonPath.read(body, "$.data.access_token");
        assertThat(jwtProvider.parseUserId(token)).contains(12L);
    }

    @Test
    void 이메일은_대소문자와_앞뒤_공백을_무시한다() throws Exception {
        login("""
                {"email":"  Jiwon@Example.COM ","password":"careerfit123!"}
                """)
                .andExpect(status().isOk());
    }

    @Test
    void 틀린_비밀번호는_401이고_last_login_at을_바꾸지_않는다() throws Exception {
        login(VALID_LOGIN.replace("careerfit123!", "wrong-password"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json(INVALID_CREDENTIALS_BODY));

        assertThat(jiwon.getLastLoginAt()).isNull();
        verify(users, never()).hasProfile(12L);
    }

    @Test
    void 없는_이메일도_틀린_비밀번호와_같은_401을_준다() throws Exception {
        login(VALID_LOGIN.replace("jiwon@", "nobody@"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json(INVALID_CREDENTIALS_BODY));
    }

    @Test
    void bcrypt_한도를_넘는_비밀번호는_500이_아니라_401이다() throws Exception {
        login(VALID_LOGIN.replace("careerfit123!", "가".repeat(25)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void 빈_입력은_칸별_메시지와_400을_반환한다() throws Exception {
        login("""
                {"email":" ","password":""}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.email").isString())
                .andExpect(jsonPath("$.error.details.password").isString());

        verifyNoInteractions(users);
    }

    @Test
    void 문자열이_아닌_비밀번호는_400을_반환한다() throws Exception {
        login(VALID_LOGIN.replace("\"careerfit123!\"", "12345678"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.password").isString());

        verifyNoInteractions(users);
    }

    // ───────── 내 정보 ─────────

    @Test
    void 로그인_후_받은_토큰으로_내_정보를_조회한다() throws Exception {
        String body = login(VALID_LOGIN).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.data.access_token");

        mvc.perform(get("/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(12))
                .andExpect(jsonPath("$.data.email").value("jiwon@example.com"))
                .andExpect(jsonPath("$.data.name").value("김지원"))
                .andExpect(jsonPath("$.data.has_profile").value(false))
                .andExpect(jsonPath("$.data.last_login_at").value("2026-12-17T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.password_hash").doesNotHaveJsonPath());
    }

    @Test
    void 토큰_없이_내_정보를_조회하면_401() throws Exception {
        mvc.perform(get("/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verifyNoInteractions(users);
    }

    @Test
    void 잘못된_토큰이나_Bearer가_아닌_헤더는_401() throws Exception {
        String token = jwtProvider.issue(12L);

        for (String header : new String[] {"Bearer not-a-jwt", token, "Basic " + token, "Bearer " + token + "x"}) {
            mvc.perform(get("/me").header(HttpHeaders.AUTHORIZATION, header))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }
        verifyNoInteractions(users);
    }

    @Test
    void 만료된_토큰은_401_TOKEN_EXPIRED() throws Exception {
        Instant twoHoursAgo = NOW.minusSeconds(7200);
        JwtProvider past = JwtProvider.of(
                new JwtProperties("test-only-secret-key-for-careerfit-0123456789", 3600),
                Clock.fixed(twoHoursAgo, ZoneOffset.UTC));

        mvc.perform(get("/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + past.issue(12L)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void 토큰은_맞지만_없는_회원이면_401() throws Exception {
        mvc.perform(get("/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(99L)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    // ───────── 로그아웃 ─────────

    @Test
    void 로그아웃은_204() throws Exception {
        mvc.perform(post("/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(12L)))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void 토큰_없이_로그아웃하면_401() throws Exception {
        mvc.perform(post("/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    private ResultActions login(String body) throws Exception {
        return mvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
