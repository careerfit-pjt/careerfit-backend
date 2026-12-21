package com.careerfit.resume.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.resume.service.ResumeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** PUT /me/primary-resume 요청 · 응답 모양 (2-09). 서비스는 가짜 */
@WebMvcTest(PrimaryResumeController.class)
class PrimaryResumeControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    ResumeService resumeService;

    MockHttpServletRequestBuilder request(String body) {
        return put("/me/primary-resume")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void 대표를_바꾸면_200과_primary_resume_id() throws Exception {
        given(resumeService.setPrimary(7L, 32L)).willReturn(32L);

        mvc.perform(request("{\"resume_id\": 32}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primary_resume_id").value(32));
    }

    @Test
    void resume_id가_없거나_숫자가_아니면_400() throws Exception {
        mvc.perform(request("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.resume_id").value("대표로 할 이력서를 골라 주세요."));
        mvc.perform(request("{\"resume_id\": \"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.resume_id").exists());
        verifyNoInteractions(resumeService);
    }

    @Test
    void 남의_이력서면_403_NOT_YOUR_RESUME_없으면_404() throws Exception {
        given(resumeService.setPrimary(7L, 40L)).willThrow(new BusinessException(ErrorCode.NOT_YOUR_RESUME));
        given(resumeService.setPrimary(7L, 41L)).willThrow(new BusinessException(ErrorCode.NOT_FOUND));

        mvc.perform(request("{\"resume_id\": 40}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("NOT_YOUR_RESUME"));
        mvc.perform(request("{\"resume_id\": 41}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 로그인_안_하면_401() throws Exception {
        mvc.perform(put("/me/primary-resume").contentType(MediaType.APPLICATION_JSON).content("{\"resume_id\": 32}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(resumeService);
    }
}
