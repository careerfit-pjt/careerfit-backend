package com.careerfit.analysis.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;

import com.careerfit.analysis.dto.AnalysisDetailResponse;
import com.careerfit.analysis.dto.AnalysisDetailResponse.Item;
import com.careerfit.analysis.dto.AnalysisDetailResponse.RequirementRef;
import com.careerfit.analysis.dto.AnalysisDetailResponse.ResumeItemRef;
import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.analysis.dto.AnalysisSummaryResponse.PositionRef;
import com.careerfit.analysis.dto.AnalysisSummaryResponse.ResumeRef;
import com.careerfit.analysis.service.AnalysisService;
import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** /analyses 요청 검사 · 응답 모양 (6-02 실행, 6-03 조회). 서비스는 가짜 */
@WebMvcTest(AnalysisController.class)
class AnalysisControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    AnalysisService analysisService;

    MockHttpServletRequestBuilder create(String body) {
        return post("/analyses")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void 분석하면_201과_분석_요약() throws Exception {
        given(analysisService.create(7L, 55L)).willReturn(new AnalysisSummaryResponse(9L, 72.5,
                new PositionRef(55L, "IT 정보보안"), new ResumeRef(31L, "2026 하반기 보안"), 6,
                OffsetDateTime.parse("2026-12-22T10:00:00+09:00")));

        mvc.perform(create("{\"position_id\": 55}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(9))
                .andExpect(jsonPath("$.data.score").value(72.5))
                .andExpect(jsonPath("$.data.position.id").value(55))
                .andExpect(jsonPath("$.data.position.name").value("IT 정보보안"))
                .andExpect(jsonPath("$.data.resume.id").value(31))
                .andExpect(jsonPath("$.data.resume.title").value("2026 하반기 보안"))
                .andExpect(jsonPath("$.data.items_count").value(6))
                .andExpect(jsonPath("$.data.created_at").value("2026-12-22T10:00:00+09:00"));
    }

    @Test
    void position_id가_없거나_숫자가_아니면_400() throws Exception {
        mvc.perform(create("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.position_id").value("분석할 모집 부문을 골라 주세요."));
        mvc.perform(create("{\"position_id\": \"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.position_id").exists());
        verifyNoInteractions(analysisService);
    }

    @ParameterizedTest
    @CsvSource({"POSITION_NOT_FOUND, 404", "NO_PRIMARY_RESUME, 422", "NO_REQUIREMENTS, 422",
            "NO_RESUME_ITEMS, 422", "AI_FAILED, 502"})
    void 실패하면_명세의_코드와_상태(ErrorCode code, int status) throws Exception {
        given(analysisService.create(any(), any())).willThrow(new BusinessException(code));

        mvc.perform(create("{\"position_id\": 55}"))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.error.code").value(code.name()));
    }

    static final AnalysisSummaryResponse SUMMARY = new AnalysisSummaryResponse(9L, 72.5,
            new PositionRef(55L, "IT 정보보안"), new ResumeRef(31L, "2026 하반기 보안"), 2,
            OffsetDateTime.parse("2026-12-22T10:00:00+09:00"));

    MockHttpServletRequestBuilder read(String url) {
        return get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L));
    }

    @Test
    void 목록은_분석_요약의_배열이고_부문으로_거를_수_있다() throws Exception {
        given(analysisService.list(7L, null)).willReturn(List.of(SUMMARY));
        given(analysisService.list(7L, 55L)).willReturn(List.of());

        mvc.perform(read("/analyses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].score").value(72.5))
                .andExpect(jsonPath("$.data[0].items_count").value(2));
        mvc.perform(read("/analyses?position_id=55"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(read("/analyses?position_id=abc")).andExpect(status().isBadRequest());
    }

    @Test
    void 결과는_명세의_AnalysisDetail_모양() throws Exception {
        given(analysisService.get(7L, 9L)).willReturn(AnalysisDetailResponse.of(SUMMARY, List.of(
                new Item("met", true, new RequirementRef(801L, "required", "정보보안 관련 전공", false),
                        new ResumeItemRef(71L, "정보보호학과 졸업"), "관련 전공임"),
                new Item("unmet", false, new RequirementRef(802L, "preferred", "꼼꼼한 분", true), null, "알 수 없음")),
                List.of("보안 관제에서 가장 먼저 확인할 로그는?")));

        mvc.perform(read("/analyses/9"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"data": {"id": 9, "score": 72.5, "position": {"id": 55, "name": "IT 정보보안"},
                          "resume": {"id": 31, "title": "2026 하반기 보안"}, "items_count": 2,
                          "created_at": "2026-12-22T10:00:00+09:00",
                          "items": [
                            {"verdict": "met", "checkable": true,
                             "requirement": {"id": 801, "type": "required", "content": "정보보안 관련 전공",
                                             "is_active": false},
                             "resume_item": {"id": 71, "content": "정보보호학과 졸업"}, "reason": "관련 전공임"},
                            {"verdict": "unmet", "checkable": false,
                             "requirement": {"id": 802, "type": "preferred", "content": "꼼꼼한 분", "is_active": true},
                             "resume_item": null, "reason": "알 수 없음"}],
                          "interview_questions": ["보안 관제에서 가장 먼저 확인할 로그는?"]}}
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @CsvSource({"FORBIDDEN, 403", "NOT_FOUND, 404"})
    void 남의_분석이나_없는_분석은_명세의_코드와_상태(ErrorCode code, int status) throws Exception {
        given(analysisService.get(any(), any())).willThrow(new BusinessException(code));

        mvc.perform(read("/analyses/9"))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.error.code").value(code.name()));
    }

    @Test
    void 토큰이_없으면_401() throws Exception {
        mvc.perform(get("/analyses")).andExpect(status().isUnauthorized());
        mvc.perform(get("/analyses/9")).andExpect(status().isUnauthorized());
        mvc.perform(post("/analyses").contentType(MediaType.APPLICATION_JSON).content("{\"position_id\": 55}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(analysisService);
    }
}
