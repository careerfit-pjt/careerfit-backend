package com.careerfit.global.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import com.careerfit.global.auth.JwtProvider;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 주소의 번호 자리가 공백이면 (/job-postings/%20) 500 이 아니라 400 + 그 칸 이름 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BlankPathVariableTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @ParameterizedTest
    @CsvSource({
            "GET,    /job-postings/%20,     id",
            "GET,    /companies/%20,        id",
            "GET,    /cover-letters/%20,    id",
            "DELETE, /applications/%20,     id",
            "PUT,    /scraps/%20,           job_posting_id",
            "GET,    /job-postings/%20%20,  id",
    })
    void 번호_자리가_공백이면_400(String method, String url, String field) throws Exception {
        // 문자열로 주면 MockMvc 가 %를 다시 바꿔서(%2520) 진짜 서버와 다른 길로 간다 → URI 로 그대로 보낸다
        URI uri = URI.create(url);
        MockHttpServletRequestBuilder request = switch (method) {
            case "GET" -> get(uri);
            case "PUT" -> put(uri);
            default -> delete(uri);
        };
        mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(1L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details." + field).value("입력값의 형식을 확인해 주세요."));
    }
}
