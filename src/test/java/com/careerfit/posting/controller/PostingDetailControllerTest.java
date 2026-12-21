package com.careerfit.posting.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.careerfit.global.auth.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 DB 로 공고 상세 · 기업 페이지 확인 (3-06) */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PostingDetailControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    JdbcTemplate jdbc;

    Long me;
    Long other;
    Long companyId;
    Long postingId;

    @BeforeEach
    void setUp() {
        me = insert("INSERT INTO users (email, name, password_hash) VALUES ('detail-me@test.careerfit', '최효은', 'x') RETURNING id");
        other = insert("INSERT INTO users (email, name, password_hash) VALUES ('detail-other@test.careerfit', '김지원', 'x') RETURNING id");
        companyId = insert("INSERT INTO companies (saramin_company_id, name, industry) VALUES ('TEST-DETAIL', '한빛은행', '은행') RETURNING id");
        postingId = posting("TEST-D1", "신입 IT 채용", "open", "2027-01-31T23:59:59+09:00", "2026-12-01T00:00:00+09:00");
    }

    // 공고 상세

    @Test
    void 공고와_부문별_요건을_종류별로_묶어서_준다() throws Exception {
        Long security = position("정보보안", true);
        requirement(security, "required", "보안 전공", true);
        requirement(security, "duty", "보안 관제", true);
        requirement(security, "preferred", "정보보안기사", true);
        requirement(security, "required", "네트워크 이해", true);
        Long backend = position("백엔드", true);
        requirement(backend, "duty", "API 개발", true);

        detail(null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(postingId))
                .andExpect(jsonPath("$.data.title").value("신입 IT 채용"))
                .andExpect(jsonPath("$.data.company.id").value(companyId))
                .andExpect(jsonPath("$.data.company.name").value("한빛은행"))
                .andExpect(jsonPath("$.data.url").value("https://example.com/TEST-D1"))
                .andExpect(jsonPath("$.data.region").value("서울 중구"))
                .andExpect(jsonPath("$.data.career").value("신입"))
                .andExpect(jsonPath("$.data.deadline").value("2027-01-31T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.close_type").value("1"))
                .andExpect(jsonPath("$.data.status").value("open"))
                .andExpect(jsonPath("$.data.positions[*].name", contains("정보보안", "백엔드")))
                .andExpect(jsonPath("$.data.positions[0].id").value(security))
                .andExpect(jsonPath("$.data.positions[0].location").value("서울 중구"))
                .andExpect(jsonPath("$.data.positions[0].requirements.required[*].content", contains("보안 전공", "네트워크 이해")))
                .andExpect(jsonPath("$.data.positions[0].requirements.preferred[*].content", contains("정보보안기사")))
                .andExpect(jsonPath("$.data.positions[0].requirements.duty[*].content", contains("보안 관제")))
                .andExpect(jsonPath("$.data.positions[1].requirements.required", hasSize(0)))
                .andExpect(jsonPath("$.data.positions[1].requirements.duty[*].content", contains("API 개발")));
    }

    @Test
    void 숨긴_부문과_숨긴_요건은_안_나온다() throws Exception {
        Long shown = position("백엔드", true);
        requirement(shown, "required", "Java", true);
        requirement(shown, "required", "옛날 요건", false);
        Long hidden = position("없어진 부문", false);
        requirement(hidden, "required", "숨긴 부문의 요건", true);

        String body = detail(null)
                .andExpect(jsonPath("$.data.positions[*].name", contains("백엔드")))
                .andExpect(jsonPath("$.data.positions[0].requirements.required[*].content", contains("Java")))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("옛날 요건", "없어진 부문", "숨긴 부문의 요건");
    }

    @Test
    void 요건이_전부_숨겨진_부문도_부문은_나온다() throws Exception {
        requirement(position("백엔드", true), "required", "옛날 요건", false);

        detail(null)
                .andExpect(jsonPath("$.data.positions[*].name", contains("백엔드")))
                .andExpect(jsonPath("$.data.positions[0].requirements.required", hasSize(0)))
                .andExpect(jsonPath("$.data.positions[0].requirements.preferred", hasSize(0)))
                .andExpect(jsonPath("$.data.positions[0].requirements.duty", hasSize(0)));
    }

    @Test
    void 본문을_아직_정리하지_않은_공고는_부문이_빈_목록이고_본문은_안_내보낸다() throws Exception {
        jdbc.update("UPDATE job_postings SET raw_content = '원문 본문' WHERE id = ?", postingId);

        String body = detail(null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.positions", hasSize(0)))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("원문 본문");
    }

    @Test
    void 다른_공고의_부문은_섞이지_않는다() throws Exception {
        Long otherPosting = posting("TEST-D2", "다른 공고", "open", null, null);
        jdbc.update("INSERT INTO positions (job_posting_id, name) VALUES (?, '다른 공고 부문')", otherPosting);

        detail(null).andExpect(jsonPath("$.data.positions", hasSize(0)));
    }

    @Test
    void 마감_공고도_closed로_보이고_마감일이_없으면_null() throws Exception {
        jdbc.update("UPDATE job_postings SET status = 'closed', deadline = NULL, close_type = '채용시' WHERE id = ?", postingId);

        detail(null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("closed"))
                .andExpect(jsonPath("$.data.deadline").value(nullValue()))
                .andExpect(jsonPath("$.data.close_type").value("2"));
    }

    @Test
    void 비로그인이면_my가_null() throws Exception {
        detail(null).andExpect(jsonPath("$.data.my").value(nullValue()));
    }

    @Test
    void 로그인했는데_한_것이_없으면_false와_null() throws Exception {
        detail(me)
                .andExpect(jsonPath("$.data.my.scrapped").value(false))
                .andExpect(jsonPath("$.data.my.application_id").value(nullValue()))
                .andExpect(jsonPath("$.data.my.cover_letter_id").value(nullValue()));
    }

    @Test
    void 내가_한_스크랩_지원_자소서만_my에_나온다() throws Exception {
        jdbc.update("INSERT INTO scraps (user_id, job_posting_id) VALUES (?, ?)", me, postingId);
        Long applicationId = insert("INSERT INTO applications (user_id, job_posting_id) VALUES (?, ?) RETURNING id", me, postingId);
        Long coverLetterId = insert("INSERT INTO cover_letters (user_id, job_posting_id, title, content) VALUES (?, ?, 't', 'c') RETURNING id", me, postingId);

        detail(me)
                .andExpect(jsonPath("$.data.my.scrapped").value(true))
                .andExpect(jsonPath("$.data.my.application_id").value(applicationId))
                .andExpect(jsonPath("$.data.my.cover_letter_id").value(coverLetterId));
        detail(other)
                .andExpect(jsonPath("$.data.my.scrapped").value(false))
                .andExpect(jsonPath("$.data.my.application_id").value(nullValue()))
                .andExpect(jsonPath("$.data.my.cover_letter_id").value(nullValue()));
    }

    @Test
    void 다른_공고에_한_것은_my에_안_나온다() throws Exception {
        Long otherPosting = posting("TEST-D2", "다른 공고", "open", null, null);
        jdbc.update("INSERT INTO scraps (user_id, job_posting_id) VALUES (?, ?)", me, otherPosting);
        jdbc.update("INSERT INTO applications (user_id, job_posting_id) VALUES (?, ?)", me, otherPosting);
        jdbc.update("INSERT INTO cover_letters (user_id, job_posting_id, title, content) VALUES (?, ?, 't', 'c')", me, otherPosting);

        detail(me)
                .andExpect(jsonPath("$.data.my.scrapped").value(false))
                .andExpect(jsonPath("$.data.my.application_id").value(nullValue()))
                .andExpect(jsonPath("$.data.my.cover_letter_id").value(nullValue()));
    }

    @Test
    void 없는_공고는_404이고_번호가_숫자가_아니면_400() throws Exception {
        send("/job-postings/" + Long.MAX_VALUE, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        send("/job-postings/abc", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    // 기업 페이지

    @Test
    void 기업_정보와_그_기업_공고를_열린_것_먼저_최신순으로_준다() throws Exception {
        posting("TEST-D2", "마감된 최신", "closed", "2026-12-10T23:59:59+09:00", "2026-12-20T00:00:00+09:00");
        posting("TEST-D3", "열린 최신", "open", null, "2026-12-15T00:00:00+09:00");
        posting("TEST-D4", "게시일 없음", "open", null, null);

        send("/companies/" + companyId, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(companyId))
                .andExpect(jsonPath("$.data.name").value("한빛은행"))
                .andExpect(jsonPath("$.data.industry").value("은행"))
                .andExpect(jsonPath("$.data.saramin_company_id").doesNotExist())
                .andExpect(jsonPath("$.data.postings[*].title",
                        contains("열린 최신", "신입 IT 채용", "게시일 없음", "마감된 최신")))
                .andExpect(jsonPath("$.data.postings[1].id").value(postingId))
                .andExpect(jsonPath("$.data.postings[1].deadline").value("2027-01-31T23:59:59+09:00"))
                .andExpect(jsonPath("$.data.postings[1].close_type").value("1"))
                .andExpect(jsonPath("$.data.postings[3].status").value("closed"));
    }

    @Test
    void 게시일이_같거나_없으면_나중에_저장된_공고가_먼저() throws Exception {
        posting("TEST-D2", "같은 날 1", "open", null, "2026-12-15T00:00:00+09:00");
        posting("TEST-D3", "같은 날 2", "open", null, "2026-12-15T00:00:00+09:00");
        posting("TEST-D4", "게시일 없음 1", "open", null, null);
        posting("TEST-D5", "게시일 없음 2", "open", null, null);

        send("/companies/" + companyId, null)
                .andExpect(jsonPath("$.data.postings[*].title",
                        contains("같은 날 2", "같은 날 1", "신입 IT 채용", "게시일 없음 2", "게시일 없음 1")));
    }

    @Test
    void 다른_기업_공고는_안_나오고_공고가_없으면_빈_목록() throws Exception {
        Long empty = insert("INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-DETAIL-2', '공고 없는 회사') RETURNING id");

        send("/companies/" + empty, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.industry").value(nullValue()))
                .andExpect(jsonPath("$.data.postings", hasSize(0)));
    }

    @Test
    void 없는_기업은_404() throws Exception {
        send("/companies/" + Long.MAX_VALUE, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    // 보조 함수

    private ResultActions detail(Long userId) throws Exception {
        return send("/job-postings/" + postingId, userId);
    }

    private ResultActions send(String url, Long userId) throws Exception {
        var request = get(url);
        if (userId != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(userId));
        }
        return mvc.perform(request);
    }

    private Long posting(String externalId, String title, String status, String deadline, String postedAt) {
        return insert("""
                INSERT INTO job_postings (company_id, external_id, url, title, region, career, close_type, status, deadline, posted_at)
                VALUES (?, ?, ?, ?, '서울 중구', '신입', '마감일', ?, ?::timestamptz, ?::timestamptz) RETURNING id
                """, companyId, externalId, "https://example.com/" + externalId, title, status, deadline, postedAt);
    }

    private Long position(String name, boolean active) {
        return insert("INSERT INTO positions (job_posting_id, name, location, is_active) VALUES (?, ?, '서울 중구', ?) RETURNING id",
                postingId, name, active);
    }

    private void requirement(Long positionId, String type, String content, boolean active) {
        jdbc.update("INSERT INTO requirements (position_id, type, content, is_active) VALUES (?, ?, ?, ?)",
                positionId, type, content, active);
    }

    private Long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
