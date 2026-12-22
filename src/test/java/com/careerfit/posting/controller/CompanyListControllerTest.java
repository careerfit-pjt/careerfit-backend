package com.careerfit.posting.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진짜 DB 로 기업 목록 · 검색 확인 (3-06 기업 탐색).
 * 로컬 DB 에 수집한 기업이 같이 있어서, 기업 이름에 이 테스트만 쓰는 표시(Zqx)를 붙이고 그 표시로 검색해 본다.
 * 끝나면 @Transactional 이 전부 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyListControllerTest {

    static final String TAG = "Zqx";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    Long busy;      // 열린 공고 3
    Long quiet;     // 열린 공고 1 + 마감 2
    Long sameA;     // 열린 공고 1, 이름순 비교용
    Long closedOnly;
    Long empty;

    @BeforeEach
    void setUp() {
        busy = company("CL-1", TAG + " 한빛소프트", "응용 소프트웨어 개발 및 공급업");
        quiet = company("CL-2", TAG + " 다온랩", "  ");
        sameA = company("CL-3", TAG + " 가람시스템", null);
        closedOnly = company("CL-4", TAG + " 마감만", "은행");
        empty = company("CL-5", TAG + " 공고없음", null);
        posting(busy, "open");
        posting(busy, "open");
        posting(busy, "open");
        posting(quiet, "open");
        posting(quiet, "closed");
        posting(quiet, "closed");
        posting(sameA, "open");
        posting(closedOnly, "closed");
    }

    @Test
    void 채용_중인_공고가_있는_기업만_공고가_많은_순_같으면_이름순으로_준다() throws Exception {
        list("q", TAG)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", contains(busy.intValue(), sameA.intValue(), quiet.intValue())))
                .andExpect(jsonPath("$.data[0].name").value(TAG + " 한빛소프트"))
                .andExpect(jsonPath("$.data[0].industry").value("응용 소프트웨어 개발 및 공급업"))
                .andExpect(jsonPath("$.data[0].open_count").value(3))
                .andExpect(jsonPath("$.data[2].open_count").value(1))   // 마감 공고는 안 셈
                .andExpect(jsonPath("$.page.page").value(1))
                .andExpect(jsonPath("$.page.size").value(20))
                .andExpect(jsonPath("$.page.total").value(3));
    }

    @Test
    void 이름순은_앞의_주식회사_표시를_떼고_가나다순() throws Exception {
        Long a = company("CL-7", "(주)" + TAG + " 나라", null);
        Long b = company("CL-8", TAG + " 마루", null);
        Long c = company("CL-9", "㈜" + TAG + " 바다", null);
        Long d = company("CL-10", "주식회사 " + TAG + " 사랑", null);
        for (Long id : new Long[] {a, b, c, d}) {
            posting(id, "open");
        }

        list("q", TAG, "size", "50")
                .andExpect(jsonPath("$.data[*].id", contains(busy.intValue(), sameA.intValue(), a.intValue(),
                        quiet.intValue(), b.intValue(), c.intValue(), d.intValue())));
    }

    @Test
    void 검색어_100자는_이모지도_한_글자로_센다() throws Exception {
        list("q", "😀".repeat(100)).andExpect(status().isOk());
        list("q", "😀".repeat(101)).andExpect(status().isBadRequest());
    }

    @Test
    void 업종이_없거나_빈칸이면_null() throws Exception {
        list("q", TAG)
                .andExpect(jsonPath("$.data[1].industry", nullValue()))   // null
                .andExpect(jsonPath("$.data[2].industry", nullValue()));  // 공백만
    }

    @Test
    void include_closed_면_채용_중인_공고가_없는_기업도_0개로_준다() throws Exception {
        list("q", TAG, "include_closed", "true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", contains(busy.intValue(), sameA.intValue(), quiet.intValue(),
                        empty.intValue(), closedOnly.intValue())))
                .andExpect(jsonPath("$.data[3].open_count").value(0))
                .andExpect(jsonPath("$.data[4].open_count").value(0))
                .andExpect(jsonPath("$.page.total").value(5));
    }

    @Test
    void 이름_일부로_대소문자_없이_찾는다() throws Exception {
        list("q", "zQX 한빛")
                .andExpect(jsonPath("$.data[*].id", contains(busy.intValue())))
                .andExpect(jsonPath("$.page.total").value(1));
    }

    @Test
    void 검색어의_퍼센트와_밑줄은_글자_그대로_찾는다() throws Exception {
        Long percent = company("CL-6", TAG + " 100%컴퍼니", null);
        posting(percent, "open");

        list("q", TAG + " 100%")
                .andExpect(jsonPath("$.data[*].id", contains(percent.intValue())));
        list("q", TAG + "_")
                .andExpect(jsonPath("$.data", hasSize(0)))
                .andExpect(jsonPath("$.page.total").value(0));
    }

    @Test
    void 페이지를_나눠도_순서가_이어지고_total_은_전체_개수() throws Exception {
        list("q", TAG, "page", "2", "size", "2")
                .andExpect(jsonPath("$.data[*].id", contains(quiet.intValue())))
                .andExpect(jsonPath("$.page.page").value(2))
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.total").value(3));
    }

    @Test
    void 검색어가_없으면_전체에서_찾는다() throws Exception {
        list("size", "50")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(lessThanOrEqualTo(50))))
                .andExpect(jsonPath("$.page.total").value(greaterThanOrEqualTo(3)));
    }

    @Test
    void 로그인_없이_볼_수_있다() throws Exception {
        list("q", TAG)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.total").value(3));
    }

    @Test
    void 잘못된_값은_칸별로_한꺼번에_알려준다() throws Exception {
        list("q", "가".repeat(101), "include_closed", "yes", "page", "0", "size", "51")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.q").value("검색어는 100자까지 넣을 수 있어요."))
                .andExpect(jsonPath("$.error.details.include_closed").value("include_closed는 true, false 중 하나로 보내 주세요."))
                .andExpect(jsonPath("$.error.details.page").value("page는 1 이상이어야 해요."))
                .andExpect(jsonPath("$.error.details.size").value("size는 1~50 사이여야 해요."));
    }

    @Test
    void 페이지가_숫자가_아니면_400() throws Exception {
        list("page", "abc").andExpect(status().isBadRequest());
    }

    /** list("q", "카카오", "page", "2") 처럼 이름 · 값을 번갈아 넣는다 */
    private ResultActions list(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/companies");
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request);
    }

    private Long company(String saraminId, String name, String industry) {
        return jdbc.queryForObject(
                "INSERT INTO companies (saramin_company_id, name, industry) VALUES (?, ?, ?) RETURNING id",
                Long.class, "TEST-" + saraminId + "-" + System.nanoTime(), name, industry);
    }

    private void posting(Long companyId, String status) {
        String externalId = "CL-TEST-" + System.nanoTime();
        jdbc.update("""
                INSERT INTO job_postings (company_id, external_id, url, title, status)
                VALUES (?, ?, ?, '기업 목록 테스트 공고', ?)
                """, companyId, externalId, "https://example.com/" + externalId, status);
    }
}
