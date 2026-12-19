package com.careerfit.global.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.careerfit.global.auth.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * DB 없이 도는 테스트. application.yml 이 깨져 있어도 여기서 실패해서 바로 알 수 있다.
 */
@WebMvcTest(HealthController.class)
class HealthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JdbcTemplate jdbcTemplate;

    @Test
    void DB가_살아있으면_200_UP() throws Exception {
        given(jdbcTemplate.queryForObject(anyString(), eq(Integer.class))).willReturn(1);

        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.db").value("UP"));
    }

    @Test
    void DB가_죽으면_503_DOWN() throws Exception {
        given(jdbcTemplate.queryForObject(anyString(), eq(Integer.class)))
                .willThrow(new CannotGetJdbcConnectionException("down"));

        mockMvc.perform(get("/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.data.db").value("DOWN"));
    }

    @Autowired
    JwtProvider jwtProvider;

    @Test
    void 토큰_없이_없는_주소를_부르면_401() throws Exception {
        mockMvc.perform(get("/nope"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 로그인하고_없는_주소를_부르면_404() throws Exception {
        String token = jwtProvider.issue(1L);

        mockMvc.perform(get("/nope").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void 브라우저_사전_확인_요청은_토큰_없어도_401_아님() throws Exception {
        mockMvc.perform(options("/me")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(401));
    }
}
