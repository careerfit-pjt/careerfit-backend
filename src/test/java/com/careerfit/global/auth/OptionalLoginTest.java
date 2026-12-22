package com.careerfit.global.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneOffset;
import java.time.Instant;

import com.careerfit.global.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @LoginUser(required = false) "로그인 선택" 확인 (2-10).
 * 진짜 컨트롤러 대신 테스트용 주소 두 개로 인터셉터 + resolver 만 따로 돌린다 (DB 없이 돎).
 */
class OptionalLoginTest {

    private static final String SECRET = "test-only-secret-key-for-careerfit-0123456789";

    private final JwtProvider jwtProvider = JwtProvider.of(new JwtProperties(SECRET, 3600), Clock.systemUTC());

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
            .addInterceptors(new AuthInterceptor(jwtProvider))
            .setCustomArgumentResolvers(new LoginUserArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void 로그인_선택_토큰이_없으면_userId_null로_통과() throws Exception {
        mockMvc.perform(get("/optional"))
                .andExpect(status().isOk())
                .andExpect(content().string("guest"));
    }

    @Test
    void 로그인_선택_토큰이_있으면_회원_번호가_들어온다() throws Exception {
        mockMvc.perform(get("/optional").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L)))
                .andExpect(status().isOk())
                .andExpect(content().string("7"));
    }

    @Test
    void 로그인_선택이어도_틀린_토큰을_보내면_401() throws Exception {
        mockMvc.perform(get("/optional").header(HttpHeaders.AUTHORIZATION, "Bearer wrong-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 로그인_필수에_만료된_토큰은_401_TOKEN_EXPIRED() throws Exception {
        mockMvc.perform(get("/required").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"))
                .andExpect(jsonPath("$.error.message").value("로그인이 만료됐어요. 다시 로그인해 주세요."));
    }

    @Test
    void 로그인_선택에_만료된_토큰은_비회원으로_통과() throws Exception {
        mockMvc.perform(get("/optional").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired()))
                .andExpect(status().isOk())
                .andExpect(content().string("guest"));
    }

    private String expired() {
        return JwtProvider.of(new JwtProperties(SECRET, 3600),
                Clock.fixed(Instant.now().minusSeconds(7200), ZoneOffset.UTC)).issue(7L);
    }

    @Test
    void 다른_키로_서명한_만료_토큰은_로그인_선택이어도_UNAUTHORIZED() throws Exception {
        String forged = JwtProvider.of(new JwtProperties("another-secret-key-for-careerfit-9876543210", 3600),
                Clock.fixed(Instant.now().minusSeconds(7200), ZoneOffset.UTC)).issue(7L);

        for (String path : new String[]{"/required", "/optional"}) {
            mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + forged))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }
    }

    @Test
    void 로그인_선택이어도_Bearer_형식이_아니면_401() throws Exception {
        mockMvc.perform(get("/optional").header(HttpHeaders.AUTHORIZATION, "Basic abc"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 로그인_필수는_그대로_토큰이_없으면_401() throws Exception {
        mockMvc.perform(get("/required"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    /** static 이 아닌 안쪽 클래스라서 다른 테스트의 컴포넌트 스캔에는 안 잡힌다 (standaloneSetup 이 직접 등록) */
    @RestController
    class TestController {

        @GetMapping("/optional")
        String optional(@LoginUser(required = false) Long userId) {
            return userId == null ? "guest" : String.valueOf(userId);
        }

        @GetMapping("/required")
        String required(@LoginUser Long userId) {
            return String.valueOf(userId);
        }
    }
}
