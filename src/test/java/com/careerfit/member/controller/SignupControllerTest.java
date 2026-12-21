package com.careerfit.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.careerfit.global.config.PasswordConfig;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.member.service.SignupService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(SignupController.class)
@Import({SignupService.class, PasswordConfig.class})
class SignupControllerTest {

    private static final String VALID_REQUEST = """
            {"email":"Jiwon@example.com","name":"김지원","password":"careerfit123!"}
            """;

    @Autowired
    MockMvc mvc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @MockitoBean
    UserRepository users;

    @Test
    void 정상_가입은_201과_회원_정보를_반환한다() throws Exception {
        User saved = mock(User.class);
        given(saved.getId()).willReturn(12L);
        given(saved.getEmail()).willReturn("jiwon@example.com");
        given(saved.getName()).willReturn("김지원");
        given(saved.getCreatedAt()).willReturn(Instant.parse("2026-12-16T03:00:00Z"));
        given(users.saveAndFlush(any(User.class))).willReturn(saved);

        signup(VALID_REQUEST)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(12))
                .andExpect(jsonPath("$.data.email").value("jiwon@example.com"))
                .andExpect(jsonPath("$.data.name").value("김지원"))
                .andExpect(jsonPath("$.data.has_profile").value(false))
                .andExpect(jsonPath("$.data.primary_resume_id").hasJsonPath())
                .andExpect(jsonPath("$.data.last_login_at").hasJsonPath())
                .andExpect(jsonPath("$.data.created_at").value("2026-12-16T12:00:00+09:00"))
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.password_hash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.access_token").doesNotHaveJsonPath());

        ArgumentCaptor<User> inserted = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(inserted.capture());
        assertThat(inserted.getValue().getEmail()).isEqualTo("jiwon@example.com");
        assertThat(inserted.getValue().getPasswordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches("careerfit123!", inserted.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void 이미_가입한_이메일은_409를_반환한다() throws Exception {
        given(users.existsByEmailIgnoreCase("jiwon@example.com")).willReturn(true);

        signup(VALID_REQUEST)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("EMAIL_TAKEN"));

        verify(users).existsByEmailIgnoreCase("jiwon@example.com");
        verifyNoMoreInteractions(users);
    }

    @Test
    void 잘못된_입력은_칸별_메시지와_400을_반환한다() throws Exception {
        signup("""
                {"email":"invalid","name":" ","password":"short"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.email").isString())
                .andExpect(jsonPath("$.error.details.name").isString())
                .andExpect(jsonPath("$.error.details.password").isString());

        verifyNoInteractions(users);
    }

    @Test
    void bcrypt_한도를_초과한_비밀번호는_400을_반환한다() throws Exception {
        signup(VALID_REQUEST.replace("careerfit123!", "가".repeat(25)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.password").value("비밀번호가 너무 길어요 (영문 72자, 한글 24자까지)"));

        verifyNoInteractions(users);
    }

    @Test
    void 잘못된_JSON은_400을_반환한다() throws Exception {
        signup("{")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(users);
    }

    @Test
    void 숫자_비밀번호는_400을_반환한다() throws Exception {
        signup(VALID_REQUEST.replace("\"careerfit123!\"", "12345678"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.password").isString());

        verifyNoInteractions(users);
    }

    @Test
    void JSON이_아닌_요청은_415를_반환한다() throws Exception {
        mvc.perform(post("/auth/signup")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("email=jiwon@example.com"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));

        verifyNoInteractions(users);
    }

    @Test
    void GET_요청은_405를_반환한다() throws Exception {
        mvc.perform(get("/auth/signup"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));

        verifyNoInteractions(users);
    }

    private ResultActions signup(String body) throws Exception {
        return mvc.perform(post("/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
