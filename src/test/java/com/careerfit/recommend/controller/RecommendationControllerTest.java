package com.careerfit.recommend.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import com.careerfit.global.auth.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** GET /recommendations (5-02). 진짜 DB, 테스트가 끝나면 되돌린다 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecommendationControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    JdbcTemplate jdbc;

    String tag;
    Long me;
    Long companyId;

    @BeforeEach
    void setUp() {
        tag = "REC-TEST-" + System.nanoTime();
        me = user();
        companyId = insert("INSERT INTO companies (saramin_company_id, name) VALUES (?, '한빛은행') RETURNING id", tag);
    }

    @Test
    void 점수_높은_순으로_부문_공고_기업과_함께() throws Exception {
        Long posting = posting("open", Instant.parse("2099-12-31T14:59:00Z"));
        Long security = position(posting, "IT 정보보안");
        Long backend = position(posting, "백엔드");
        recommend(me, backend, null, 70.25, "recalculated", "2026-12-19T00:00:00Z");
        recommend(me, security, null, 86.5, "new_posting", "2026-12-18T21:10:00Z");

        list(me, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].score").value(86.5))
                .andExpect(jsonPath("$.data[0].reason").value("new_posting"))
                .andExpect(jsonPath("$.data[0].position.id").value(security))
                .andExpect(jsonPath("$.data[0].position.name").value("IT 정보보안"))
                .andExpect(jsonPath("$.data[0].job_posting.id").value(posting))
                .andExpect(jsonPath("$.data[0].job_posting.title").value("테스트 공고"))
                .andExpect(jsonPath("$.data[0].job_posting.deadline").value("2099-12-31T23:59:00+09:00"))
                .andExpect(jsonPath("$.data[0].company.id").value(companyId))
                .andExpect(jsonPath("$.data[0].company.name").value("한빛은행"))
                .andExpect(jsonPath("$.data[0].created_at").value("2026-12-19T06:10:00+09:00"))
                .andExpect(jsonPath("$.data[1].score").value(70.25))
                .andExpect(jsonPath("$.page.page").value(1))
                .andExpect(jsonPath("$.page.size").value(20))
                .andExpect(jsonPath("$.page.total").value(2));
    }

    @Test
    void 마감_공고와_숨긴_부문과_남의_추천은_빠진다() throws Exception {
        Long open = position(posting("open", future()), "보임");
        Long noDeadline = position(posting("open", null), "마감일 없음");
        Long closed = position(posting("closed", future()), "마감");
        Long expired = position(posting("open", Instant.now().minus(Duration.ofHours(1))), "마감 처리 전");
        Long hidden = position(posting("open", future()), "숨긴 부문");
        jdbc.update("UPDATE positions SET is_active = FALSE WHERE id = ?", hidden);
        Long other = user();
        for (Long position : new Long[] {open, noDeadline, closed, expired, hidden}) {
            recommend(me, position, null, 50, "recalculated", "2026-12-19T00:00:00Z");
        }
        recommend(other, open, null, 99, "recalculated", "2026-12-19T00:00:00Z");

        list(me, "").andExpect(jsonPath("$.data[*].position.name", contains("보임", "마감일 없음")))
                .andExpect(jsonPath("$.data[1].job_posting.deadline").doesNotExist())
                .andExpect(jsonPath("$.page.total").value(2));
    }

    @Test
    void 점수가_같으면_최근_추천_그다음_부문_번호_순() throws Exception {
        Long posting = posting("open", future());
        Long first = position(posting, "A");
        Long second = position(posting, "B");
        Long newest = position(posting, "C");
        recommend(me, second, null, 80, "recalculated", "2026-12-19T00:00:00Z");
        recommend(me, first, null, 80, "recalculated", "2026-12-19T00:00:00Z");
        recommend(me, newest, null, 80, "new_posting", "2026-12-20T00:00:00Z");

        list(me, "").andExpect(jsonPath("$.data[*].position.name", contains("C", "A", "B")));
    }

    @Test
    void 페이지를_나눠도_total은_전체_개수() throws Exception {
        Long posting = posting("open", future());
        for (int i = 1; i <= 5; i++) {
            recommend(me, position(posting, "부문 " + i), null, 90 - i, "recalculated", "2026-12-19T00:00:00Z");
        }

        list(me, "?page=2&size=2").andExpect(jsonPath("$.data[*].position.name", contains("부문 3", "부문 4")))
                .andExpect(jsonPath("$.page.page").value(2))
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.total").value(5));
        list(me, "?page=4&size=2").andExpect(jsonPath("$.data", hasSize(0)))
                .andExpect(jsonPath("$.page.total").value(5));
        list(me, "?page=2147483647&size=50").andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void basis는_가장_최근_추천이_쓴_이력서() throws Exception {
        Long old = resume(me, "예전 이력서");
        Long current = resume(me, "2026 하반기 백엔드");
        Long posting = posting("open", future());
        recommend(me, position(posting, "A"), old, 60, "recalculated", "2026-12-18T00:00:00Z");
        recommend(me, position(posting, "B"), current, 70, "recalculated", "2026-12-19T00:00:00Z");

        list(me, "").andExpect(jsonPath("$.basis.resume_id").value(current))
                .andExpect(jsonPath("$.basis.title").value("2026 하반기 백엔드"));
    }

    @Test
    void 가입_폼_기준이거나_추천이_없으면_basis는_null() throws Exception {
        list(me, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)))
                .andExpect(jsonPath("$.basis").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"basis\":null")))
                .andExpect(jsonPath("$.page.total").value(0));

        recommend(me, position(posting("open", future()), "A"), null, 60, "recalculated", "2026-12-19T00:00:00Z");
        list(me, "").andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.basis").doesNotExist());
    }

    @ParameterizedTest
    @CsvSource({"?page=0, page", "?size=0, size", "?size=51, size", "?page=abc, page"})
    void page_size가_틀리면_400(String query, String field) throws Exception {
        list(me, query).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details." + field).exists());
    }

    @Test
    void 토큰이_없으면_401_없는_회원도_401() throws Exception {
        mvc.perform(get("/recommendations")).andExpect(status().isUnauthorized());
        list(Long.MAX_VALUE, "").andExpect(status().isUnauthorized());
    }

    // 보조 함수

    @Test
    void 요건이_있는_부문이_점수가_낮아도_먼저_오고_has_requirements_로_알려_준다() throws Exception {
        Long posting = posting("open", future());
        Long withReq = position(posting, "요건 있음");
        Long titleOnly = position(posting, "제목만");
        requirement(withReq, "Java 경험", true);
        recommend(me, withReq, null, 60, "recalculated", "2026-12-19T00:00:00Z");
        recommend(me, titleOnly, null, 90, "recalculated", "2026-12-19T00:00:00Z");

        list(me, "").andExpect(jsonPath("$.data[*].position.name", contains("요건 있음", "제목만")))
                .andExpect(jsonPath("$.data[0].score").value(60.0))
                .andExpect(jsonPath("$.data[0].has_requirements").value(true))
                .andExpect(jsonPath("$.data[1].score").value(90.0))
                .andExpect(jsonPath("$.data[1].has_requirements").value(false));
    }

    @Test
    void 숨긴_요건만_있으면_요건_없는_부문으로_본다() throws Exception {
        Long posting = posting("open", future());
        Long hiddenOnly = position(posting, "숨긴 요건만");
        Long withReq = position(posting, "요건 있음");
        requirement(hiddenOnly, "숨긴 요건", false);
        requirement(withReq, "Spring", true);
        recommend(me, hiddenOnly, null, 95, "recalculated", "2026-12-19T00:00:00Z");
        recommend(me, withReq, null, 50, "recalculated", "2026-12-19T00:00:00Z");

        list(me, "").andExpect(jsonPath("$.data[*].position.name", contains("요건 있음", "숨긴 요건만")))
                .andExpect(jsonPath("$.data[1].has_requirements").value(false));
    }

    @Test
    void 페이지를_넘겨도_요건_있는_부문_먼저_순서가_이어진다() throws Exception {
        Long posting = posting("open", future());
        // 요건 있음 70 · 65 · 60, 요건 없음 99 · 98
        for (int i = 0; i < 3; i++) {
            Long id = position(posting, "있음 " + (70 - i * 5));
            requirement(id, "요건 " + i, true);
            recommend(me, id, null, 70 - i * 5, "recalculated", "2026-12-19T00:00:00Z");
        }
        for (int i = 0; i < 2; i++) {
            recommend(me, position(posting, "없음 " + (99 - i)), null, 99 - i, "recalculated", "2026-12-19T00:00:00Z");
        }

        list(me, "?page=1&size=2").andExpect(jsonPath("$.data[*].position.name", contains("있음 70", "있음 65")));
        list(me, "?page=2&size=2").andExpect(jsonPath("$.data[*].position.name", contains("있음 60", "없음 99")));
        list(me, "?page=3&size=2").andExpect(jsonPath("$.data[*].position.name", contains("없음 98")))
                .andExpect(jsonPath("$.page.total").value(5));
    }

    private void requirement(Long positionId, String content, boolean active) {
        jdbc.update("INSERT INTO requirements (position_id, type, content, is_active) VALUES (?, 'required', ?, ?)",
                positionId, content, active);
    }

    private ResultActions list(Long userId, String query) throws Exception {
        return mvc.perform(get("/recommendations" + query)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(userId)));
    }

    private static Instant future() {
        return Instant.now().plus(Duration.ofDays(30));
    }

    private Long user() {
        return insert("INSERT INTO users (email, name, password_hash) VALUES (?, '테스트', 'x') RETURNING id",
                tag + "-" + System.nanoTime() + "@test.local");
    }

    private Long posting(String status, Instant deadline) {
        return insert("INSERT INTO job_postings (company_id, external_id, url, title, status, deadline) "
                        + "VALUES (?, ?, 'https://example.test', '테스트 공고', ?, ?) RETURNING id",
                companyId, tag + "-" + System.nanoTime(), status, deadline == null ? null : Timestamp.from(deadline));
    }

    private Long position(Long postingId, String name) {
        return insert("INSERT INTO positions (job_posting_id, name) VALUES (?, ?) RETURNING id", postingId, name);
    }

    private Long resume(Long userId, String title) {
        return insert("INSERT INTO resumes (user_id, title) VALUES (?, ?) RETURNING id", userId, title);
    }

    private void recommend(Long userId, Long positionId, Long resumeId, double score, String reason, String createdAt) {
        jdbc.update("INSERT INTO recommendations (user_id, position_id, resume_id, score, reason, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)", userId, positionId, resumeId, score, reason,
                Timestamp.from(Instant.parse(createdAt)));
    }

    private Long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
