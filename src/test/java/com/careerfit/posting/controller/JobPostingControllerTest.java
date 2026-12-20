package com.careerfit.posting.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.response.PageResponse;
import com.careerfit.posting.dto.JobPostingSearchCondition;
import com.careerfit.posting.dto.JobPostingSearchCondition.Career;
import com.careerfit.posting.dto.JobPostingSearchCondition.Sort;
import com.careerfit.posting.dto.JobPostingSearchCondition.StatusFilter;
import com.careerfit.posting.dto.JobPostingSummaryResponse;
import com.careerfit.posting.dto.JobPostingSummaryResponse.CompanyRef;
import com.careerfit.posting.service.JobPostingService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 요청 값 · 로그인 선택 · 응답 모양 확인. DB 없이 돌고, 서비스는 가짜로 바꿔 둔다 */
@WebMvcTest(JobPostingController.class)
class JobPostingControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    JobPostingService jobPostingService;

    private static final JobPostingSummaryResponse POSTING = new JobPostingSummaryResponse(
            101L, "[샘플테크] DevOps 엔지니어", new CompanyRef(9L, "(주)샘플테크"), "서울 구로구", "경력 2~5년",
            OffsetDateTime.parse("2027-02-15T23:59:59+09:00"), "1", "open", true);

    @Test
    void 비로그인도_목록을_볼_수_있고_명세_모양으로_응답한다() throws Exception {
        given(jobPostingService.search(any(), isNull())).willReturn(PageResponse.of(List.of(POSTING), 1, 20, 8));

        mvc.perform(get("/job-postings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(101))
                .andExpect(jsonPath("$.data[0].company.id").value(9))
                .andExpect(jsonPath("$.data[0].company.name").value("(주)샘플테크"))
                .andExpect(jsonPath("$.data[0].deadline").value("2027-02-15T23:59:59+09:00"))
                .andExpect(jsonPath("$.data[0].close_type").value("1"))
                .andExpect(jsonPath("$.data[0].is_scrapped").value(true))
                .andExpect(jsonPath("$.page.page").value(1))
                .andExpect(jsonPath("$.page.size").value(20))
                .andExpect(jsonPath("$.page.total").value(8));

        verify(jobPostingService).search(any(), isNull());
    }

    @Test
    void 값을_안_보내면_open_최신순_1페이지_20개() throws Exception {
        given(jobPostingService.search(any(), any())).willReturn(PageResponse.of(List.of(), 1, 20, 0));

        mvc.perform(get("/job-postings")).andExpect(status().isOk());

        ArgumentCaptor<JobPostingSearchCondition> captor = ArgumentCaptor.forClass(JobPostingSearchCondition.class);
        verify(jobPostingService).search(captor.capture(), isNull());
        assertThat(captor.getValue())
                .isEqualTo(JobPostingSearchCondition.of(null, null, 1, 20));
        assertThat(captor.getValue().status()).isEqualTo(StatusFilter.OPEN);
        assertThat(captor.getValue().sort()).isEqualTo(Sort.LATEST);
        assertThat(captor.getValue().career()).isEqualTo(Career.ANY);
        assertThat(captor.getValue().regions()).isEmpty();
    }

    @Test
    void 로그인하면_회원_번호를_서비스에_넘긴다() throws Exception {
        given(jobPostingService.search(any(), eq(7L))).willReturn(PageResponse.of(List.of(), 2, 10, 0));

        mvc.perform(get("/job-postings")
                        .param("status", "all").param("sort", "deadline").param("page", "2").param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(7L)))
                .andExpect(status().isOk());

        verify(jobPostingService)
                .search(JobPostingSearchCondition.of("all", "deadline", 2, 10), 7L);
    }

    @Test
    void 검색어와_필터를_읽는다_배열은_쉼표나_같은_이름_여러_번() throws Exception {
        given(jobPostingService.search(any(), any())).willReturn(PageResponse.of(List.of(), 1, 20, 0));

        mvc.perform(get("/job-postings")
                        .param("q", "  백엔드 ")
                        .param("regions", "101000,102000")
                        .param("roles", "84").param("roles", "272")
                        .param("career", "new")
                        .param("job_types", "정규직,계약직"))
                .andExpect(status().isOk());

        ArgumentCaptor<JobPostingSearchCondition> captor = ArgumentCaptor.forClass(JobPostingSearchCondition.class);
        verify(jobPostingService).search(captor.capture(), isNull());
        JobPostingSearchCondition condition = captor.getValue();
        assertThat(condition.q()).isEqualTo("백엔드");
        assertThat(condition.regions()).containsExactly("101000", "102000");
        assertThat(condition.roles()).containsExactly("84", "272");
        assertThat(condition.career()).isEqualTo(Career.NEW);
        assertThat(condition.jobTypes()).containsExactly("정규직", "계약직");
    }

    @Test
    void 틀린_토큰을_보내면_401() throws Exception {
        mvc.perform(get("/job-postings").header(HttpHeaders.AUTHORIZATION, "Bearer wrong-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        verifyNoInteractions(jobPostingService);
    }

    @Test
    void 틀린_값은_400이고_details에_칸별_문구() throws Exception {
        mvc.perform(get("/job-postings")
                        .param("career", "senior")
                        .param("status", "deleted").param("sort", "popular").param("page", "0").param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.career").exists())
                .andExpect(jsonPath("$.error.details.status").exists())
                .andExpect(jsonPath("$.error.details.sort").exists())
                .andExpect(jsonPath("$.error.details.page").exists())
                .andExpect(jsonPath("$.error.details.size").exists());

        verifyNoInteractions(jobPostingService);
    }

    @Test
    void page가_숫자가_아니면_500이_아니라_400() throws Exception {
        mvc.perform(get("/job-postings").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.page").exists());
    }
}
