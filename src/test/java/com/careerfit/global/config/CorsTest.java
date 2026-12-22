package com.careerfit.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

/** 화면 서버가 다른 주소에서 API 를 부를 때 (CORS). 기본 허용 주소 localhost:5173 · localhost:3000 */
@SpringBootTest
@AutoConfigureMockMvc
class CorsTest {

    private static final String FRONT = "http://localhost:5173";

    @Autowired
    MockMvc mvc;

    @Test
    void 로그인이_필요한_주소도_사전_요청은_토큰_없이_200이고_허용_헤더를_준다() throws Exception {
        mvc.perform(options("/me/profile")
                        .header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,POST,PUT,PATCH,DELETE"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "3600"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                .andExpect(result -> assertThat(Arrays.stream(result.getResponse()
                        .getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS).split(",")).map(String::strip).toList())
                        .containsExactlyInAnyOrder("authorization", "content-type"));
    }

    @Test
    void 다른_포트_3000도_허용() throws Exception {
        mvc.perform(options("/job-postings")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));
    }

    @Test
    void 허용하지_않은_주소는_사전_요청이_403이고_허용_헤더가_없다() throws Exception {
        mvc.perform(options("/me/profile")
                        .header(HttpHeaders.ORIGIN, "http://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void 허용하지_않은_메서드는_사전_요청이_403() throws Exception {
        mvc.perform(options("/me/profile")
                        .header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "TRACE"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 본_요청은_401_에러여도_허용_헤더가_붙어서_화면이_에러를_읽을_수_있다() throws Exception {
        mvc.perform(get("/me").header(HttpHeaders.ORIGIN, FRONT))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT));
    }

    @Test
    void 로그인_없이_되는_주소의_본_요청에도_허용_헤더() throws Exception {
        mvc.perform(get("/codes").param("type", "education").header(HttpHeaders.ORIGIN, FRONT))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void 허용_주소가_비었거나_별표면_서버가_뜨지_않는다() {
        assertThatThrownBy(() -> new CorsProperties(List.of())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new CorsProperties(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new CorsProperties(List.of(" "))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new CorsProperties(List.of("*"))).isInstanceOf(IllegalStateException.class);
        assertThat(new CorsProperties(List.of(" http://a.com ", "")).allowedOrigins()).containsExactly("http://a.com");
    }
}
