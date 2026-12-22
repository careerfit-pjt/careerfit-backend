package com.careerfit.resume.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.resume.dto.ResumeItemInput;
import com.careerfit.resume.dto.ResumeRevisionRequest;
import com.careerfit.resume.dto.ResumeRevisionResponse;
import com.careerfit.resume.service.ResumeService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** POST /resumes/{id}/revisions 요청 검사 · 응답 모양 (3-05). 서비스는 가짜 */
@WebMvcTest(ResumeController.class)
class ResumeRevisionControllerTest {

    static final String ONE_ITEM = "{\"items\": [{\"type\": \"career\", \"content\": \"학과 전산실 근로 6개월\"}]}";

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    ResumeService resumeService;

    MockHttpServletRequestBuilder revise(long resumeId, String body) {
        return post("/resumes/{id}/revisions", resumeId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void 수정하면_201과_새_이력서_요약_suggest_primary() throws Exception {
        given(resumeService.revise(eq(7L), eq(31L), any())).willReturn(new ResumeRevisionResponse(
                40L, "2026 하반기 백엔드 (수정)", null, false, 2,
                OffsetDateTime.parse("2026-12-22T00:10:00+09:00"), false, true));

        mvc.perform(revise(31, """
                        {"title": "2026 하반기 백엔드 (수정)",
                         "items": [{"type": "career", "content": "학과 전산실 근로 6개월"},
                                   {"type": "skill", "content": "Java"}]}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(40))
                .andExpect(jsonPath("$.data.title").value("2026 하반기 백엔드 (수정)"))
                .andExpect(jsonPath("$.data.file_url").isEmpty())
                .andExpect(jsonPath("$.data.is_primary").value(false))
                .andExpect(jsonPath("$.data.items_count").value(2))
                .andExpect(jsonPath("$.data.created_at").value("2026-12-22T00:10:00+09:00"))
                .andExpect(jsonPath("$.data.suggest_primary").value(true));

        ArgumentCaptor<ResumeRevisionRequest> captor = ArgumentCaptor.forClass(ResumeRevisionRequest.class);
        verify(resumeService).revise(eq(7L), eq(31L), captor.capture());
        assertThat(captor.getValue().items()).containsExactly(
                new ResumeItemInput("career", "학과 전산실 근로 6개월"),
                new ResumeItemInput("skill", "Java"));
    }

    @Test
    void 제목은_안_보내도_된다() throws Exception {
        given(resumeService.revise(eq(7L), eq(31L), any())).willReturn(new ResumeRevisionResponse(
                40L, "2026 하반기 백엔드", null, false, 1, OffsetDateTime.parse("2026-12-22T00:10:00+09:00"), false, false));

        mvc.perform(revise(31, ONE_ITEM))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.suggest_primary").value(false));
    }

    @Test
    void items가_없거나_비었으면_400() throws Exception {
        mvc.perform(revise(31, "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.items").value("이력서 줄을 1개 이상 넣어 주세요."));
        mvc.perform(revise(31, "{\"items\": []}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.items").value("이력서 줄을 1개 이상 넣어 주세요."));
        mvc.perform(revise(31, "{\"items\": [null]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['items[0]']").value("이력서 줄을 확인해 주세요."));
        verifyNoInteractions(resumeService);
    }

    @Test
    void 줄이_200개를_넘으면_400() throws Exception {
        String item = "{\"type\": \"skill\", \"content\": \"Java\"}";
        String items = String.join(",", java.util.Collections.nCopies(ResumeRevisionRequest.ITEMS_MAX + 1, item));

        mvc.perform(revise(31, "{\"items\": [" + items + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.items").value("이력서 줄은 200개까지 넣을 수 있어요."));
        verifyNoInteractions(resumeService);
    }

    @Test
    void 줄_종류가_틀리거나_내용이_비었으면_그_줄_번호로_400() throws Exception {
        mvc.perform(revise(31, """
                        {"items": [{"type": "career", "content": "근로 6개월"},
                                   {"type": "hobby", "content": "등산"},
                                   {"type": "skill", "content": "   "},
                                   {"content": "종류 없음"}]}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['items[1].type']")
                        .value("줄 종류는 career, project, skill, certificate, education 중 하나예요."))
                .andExpect(jsonPath("$.error.details['items[2].content']").value("내용을 입력해 주세요."))
                .andExpect(jsonPath("$.error.details['items[3].type']").value("줄 종류를 골라 주세요."));
        verifyNoInteractions(resumeService);
    }

    @Test
    void 내용에_NULL_문자가_있거나_2000자를_넘으면_400() throws Exception {
        String tooLong = "가".repeat(ResumeItemInput.CONTENT_MAX + 1);
        mvc.perform(revise(31, "{\"items\": [{\"type\": \"project\", \"content\": \"a\\u0000b\"},"
                        + "{\"type\": \"project\", \"content\": \"" + tooLong + "\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['items[0].content']").value("내용에 쓸 수 없는 문자가 있어요."))
                .andExpect(jsonPath("$.error.details['items[1].content']").value("내용은 2,000자까지 쓸 수 있어요."));
        verifyNoInteractions(resumeService);
    }

    @Test
    void 내용은_여러_줄이어도_된다() throws Exception {
        given(resumeService.revise(eq(7L), eq(31L), any())).willReturn(new ResumeRevisionResponse(
                40L, "제목", null, false, 1, OffsetDateTime.parse("2026-12-22T00:10:00+09:00"), false, false));

        mvc.perform(revise(31, "{\"items\": [{\"type\": \"project\", \"content\": \"쇼핑몰 API\\n- 결제 담당\"}]}"))
                .andExpect(status().isCreated());
    }

    @Test
    void 제목에_제어_문자가_있거나_100자를_넘으면_400() throws Exception {
        mvc.perform(revise(31, "{\"title\": \"줄\\n바꿈\", \"items\": [{\"type\": \"skill\", \"content\": \"Java\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.title").value("제목에 쓸 수 없는 문자가 있어요."));
        mvc.perform(revise(31, "{\"title\": \"" + "가".repeat(101) + "\", \"items\": [{\"type\": \"skill\", \"content\": \"Java\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.title").value("제목은 100자까지 쓸 수 있어요."));
        verifyNoInteractions(resumeService);
    }

    @Test
    void 문자열_칸에_숫자를_보내면_400() throws Exception {
        mvc.perform(revise(31, "{\"items\": [{\"type\": \"skill\", \"content\": 123}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mvc.perform(revise(31, "{\"title\": 1, \"items\": [{\"type\": \"skill\", \"content\": \"Java\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.title").exists());
        verifyNoInteractions(resumeService);
    }

    @Test
    void 남의_이력서면_403_없으면_404() throws Exception {
        given(resumeService.revise(eq(7L), eq(31L), any())).willThrow(new BusinessException(ErrorCode.FORBIDDEN));
        given(resumeService.revise(eq(7L), eq(99L), any())).willThrow(new BusinessException(ErrorCode.NOT_FOUND));

        mvc.perform(revise(31, ONE_ITEM))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mvc.perform(revise(99, ONE_ITEM))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void 로그인_안_하면_401() throws Exception {
        mvc.perform(post("/resumes/31/revisions").contentType(MediaType.APPLICATION_JSON).content(ONE_ITEM))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(resumeService);
    }
}
