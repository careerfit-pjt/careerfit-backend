package com.careerfit.coverletter.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.careerfit.coverletter.dto.CoverLetterFeedbackResponse;
import com.careerfit.coverletter.dto.CoverLetterFeedbackResponse.PositionRef;
import com.careerfit.coverletter.service.CoverLetterFeedbackService;
import com.careerfit.coverletter.service.CoverLetterService;
import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** POST /cover-letters/{id}/feedback 응답 모양 (6-05). 서비스는 가짜 */
@WebMvcTest(CoverLetterController.class)
class CoverLetterFeedbackControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    CoverLetterService coverLetterService;

    @MockitoBean
    CoverLetterFeedbackService feedbackService;

    MockHttpServletRequestBuilder feedback(long id) {
        return post("/cover-letters/" + id + "/feedback")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L));
    }

    @Test
    void 첨삭하면_200과_첨삭_글_시각_부문_이력서_번호() throws Exception {
        given(feedbackService.feedback(7L, 3L)).willReturn(CoverLetterFeedbackResponse.of("첫 문단에...",
                Instant.parse("2026-12-21T01:00:00Z"), new PositionRef(55L, "IT 정보보안"), 31L));

        mvc.perform(feedback(3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.feedback").value("첫 문단에..."))
                .andExpect(jsonPath("$.data.feedback_at").value("2026-12-21T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.position.id").value(55))
                .andExpect(jsonPath("$.data.position.name").value("IT 정보보안"))
                .andExpect(jsonPath("$.data.resume_id").value(31));
    }

    @Test
    void 가입_폼_태그로_첨삭했으면_resume_id는_null() throws Exception {
        given(feedbackService.feedback(7L, 3L)).willReturn(CoverLetterFeedbackResponse.of("첨삭",
                Instant.parse("2026-12-21T01:00:00Z"), new PositionRef(55L, "IT 정보보안"), null));

        mvc.perform(feedback(3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resume_id").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource({"NOT_FOUND, 404", "FORBIDDEN, 403", "NOT_LINKED_TO_POSTING, 422", "NO_POSITIONS, 422",
            "COVER_LETTER_CHANGED, 409", "AI_FAILED, 502"})
    void 실패하면_코드와_상태(ErrorCode code, int status) throws Exception {
        given(feedbackService.feedback(any(), any())).willThrow(new BusinessException(code));

        mvc.perform(feedback(3))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.error.code").value(code.name()));
    }

    @Test
    void 토큰이_없으면_401() throws Exception {
        mvc.perform(post("/cover-letters/3/feedback")).andExpect(status().isUnauthorized());
        verifyNoInteractions(feedbackService);
    }
}
