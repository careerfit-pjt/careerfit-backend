package com.careerfit.activity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.posting.entity.Company;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.CompanyRepository;
import com.careerfit.posting.repository.JobPostingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진짜 DB 로 스크랩 API 확인 (5-07). 공고 · 회원은 테스트에서 지어낸 값이고, 끝나면 @Transactional 이 되돌린다.
 * 한 트랜잭션 안에서는 created_at 기본값(CURRENT_TIMESTAMP)이 모두 같아서, 순서를 볼 때는 created_at 을 직접 넣는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ScrapControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    UserRepository users;

    @Autowired
    CompanyRepository companies;

    @Autowired
    JobPostingRepository jobPostings;

    @Autowired
    JdbcTemplate jdbcTemplate;

    Long me;
    Long other;
    String myToken;
    String otherToken;
    Company company;
    Long openPosting;      // 마감일 먼 미래, open
    Long closedPosting;    // 표에서 status = closed
    Long expiredPosting;   // 마감일은 지났지만 표의 status 는 아직 open
    Long alwaysPosting;    // 상시채용이라 마감일 없음

    @BeforeEach
    void setUp() {
        me = users.save(new User("scrap-me@test.careerfit", "심민아", "hash")).getId();
        other = users.save(new User("scrap-other@test.careerfit", "김지원", "hash")).getId();
        myToken = jwtProvider.issue(me);
        otherToken = jwtProvider.issue(other);

        company = companies.save(Company.builder()
                .saraminCompanyId("TEST-SCRAP-COMPANY")
                .name("(주)테스트뱅크")
                .build());
        openPosting = posting("TEST-SCRAP-OPEN", "2027 신입 IT 채용", Instant.parse("2099-02-15T14:59:59Z"), "마감일");
        closedPosting = posting("TEST-SCRAP-CLOSED", "2026 하반기 백엔드", Instant.parse("2099-03-01T14:59:59Z"), "마감일");
        expiredPosting = posting("TEST-SCRAP-EXPIRED", "2025 상반기 공채", Instant.parse("2025-03-31T14:59:59Z"), "마감일");
        alwaysPosting = posting("TEST-SCRAP-ALWAYS", "데이터 엔지니어 상시", null, "상시");
        jdbcTemplate.update("UPDATE job_postings SET status = 'closed' WHERE id = ?", closedPosting);
    }

    // ───────── 담기 ─────────

    @Test
    void 담으면_204이고_스크랩_줄이_생김() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(scrapCount(me, openPosting)).isEqualTo(1);
    }

    @Test
    void 같은_공고를_두_번_담아도_둘_다_204이고_줄은_하나() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        assertThat(scrapCount(me, openPosting)).isEqualTo(1);
    }

    @Test
    void 다시_담아도_처음_담은_시각이_그대로() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        setCreatedAt(me, openPosting, "2026-12-01T00:00:00Z");

        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(jsonPath("$.data[0].created_at").value("2026-12-01T09:00:00+09:00"));
    }

    @Test
    void 다른_회원이_같은_공고를_담으면_각자_한_줄씩() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(put("/scraps/{id}", openPosting), otherToken)).andExpect(status().isNoContent());

        assertThat(scrapCount(me, openPosting)).isEqualTo(1);
        assertThat(scrapCount(other, openPosting)).isEqualTo(1);
    }

    @Test
    void 마감된_공고도_담을_수_있음() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", closedPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(put("/scraps/{id}", expiredPosting), myToken)).andExpect(status().isNoContent());

        assertThat(scrapCount(me, closedPosting)).isEqualTo(1);
        assertThat(scrapCount(me, expiredPosting)).isEqualTo(1);
    }

    @Test
    void 없는_공고를_담으면_404() throws Exception {
        long missing = maxPostingId() + 1000;

        mvc.perform(auth(put("/scraps/{id}", missing), myToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("찾을 수 없어요."));

        assertThat(scrapCountOf(me)).isZero();
    }

    @Test
    void 공고_번호가_0이나_음수면_404() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", 0), myToken)).andExpect(status().isNotFound());
        mvc.perform(auth(put("/scraps/{id}", -1), myToken)).andExpect(status().isNotFound());
    }

    @Test
    void 공고_번호가_숫자가_아니면_400() throws Exception {
        mvc.perform(auth(put("/scraps/abc"), myToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.job_posting_id").exists());
        mvc.perform(auth(delete("/scraps/abc"), myToken))
                .andExpect(status().isBadRequest());
        // long 범위를 넘는 숫자도 형식 오류
        mvc.perform(auth(put("/scraps/99999999999999999999"), myToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 토큰은_맞는데_회원이_없으면_담기는_401() throws Exception {
        String ghostToken = jwtProvider.issue(maxUserId() + 1000);

        mvc.perform(auth(put("/scraps/{id}", openPosting), ghostToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    // ───────── 취소 ─────────

    @Test
    void 취소하면_204이고_줄이_지워짐() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        mvc.perform(auth(delete("/scraps/{id}", openPosting), myToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(scrapCount(me, openPosting)).isZero();
    }

    @Test
    void 담지_않은_공고나_없는_공고를_취소해도_204() throws Exception {
        mvc.perform(auth(delete("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(delete("/scraps/{id}", maxPostingId() + 1000), myToken)).andExpect(status().isNoContent());
    }

    @Test
    void 두_번_취소해도_204() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        mvc.perform(auth(delete("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(delete("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
    }

    @Test
    void 취소는_내_스크랩만_지우고_남의_스크랩은_그대로() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(put("/scraps/{id}", openPosting), otherToken)).andExpect(status().isNoContent());

        mvc.perform(auth(delete("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        assertThat(scrapCount(me, openPosting)).isZero();
        assertThat(scrapCount(other, openPosting)).isEqualTo(1);
    }

    @Test
    void 취소한_뒤_다시_담을_수_있음() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(delete("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        assertThat(scrapCount(me, openPosting)).isEqualTo(1);
    }

    // ───────── 목록 ─────────

    @Test
    void 담은_게_없으면_빈_목록() throws Exception {
        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0))
                .andExpect(jsonPath("$.page").doesNotExist());
    }

    @Test
    void 목록_한_줄은_명세의_Scrap_모양() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        setCreatedAt(me, openPosting, "2026-12-21T03:00:00Z");

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].job_posting.id").value(openPosting))
                .andExpect(jsonPath("$.data[0].job_posting.title").value("2027 신입 IT 채용"))
                .andExpect(jsonPath("$.data[0].job_posting.deadline").value("2099-02-15T23:59:59+09:00"))
                .andExpect(jsonPath("$.data[0].job_posting.status").value("open"))
                .andExpect(jsonPath("$.data[0].job_posting.company.id").value(company.getId()))
                .andExpect(jsonPath("$.data[0].job_posting.company.name").value("(주)테스트뱅크"))
                .andExpect(jsonPath("$.data[0].created_at").value("2026-12-21T12:00:00+09:00"));
    }

    @Test
    void 최근에_담은_것이_먼저() throws Exception {
        for (Long posting : new Long[]{openPosting, closedPosting, alwaysPosting}) {
            mvc.perform(auth(put("/scraps/{id}", posting), myToken)).andExpect(status().isNoContent());
        }
        setCreatedAt(me, openPosting, "2026-12-20T00:00:00Z");
        setCreatedAt(me, closedPosting, "2026-12-21T00:00:00Z");
        setCreatedAt(me, alwaysPosting, "2026-12-19T00:00:00Z");

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(jsonPath("$.data[0].job_posting.id").value(closedPosting))
                .andExpect(jsonPath("$.data[1].job_posting.id").value(openPosting))
                .andExpect(jsonPath("$.data[2].job_posting.id").value(alwaysPosting));
    }

    @Test
    void 담은_시각이_같으면_공고_번호_큰_것이_먼저() throws Exception {
        // 같은 트랜잭션이라 created_at 이 모두 같음
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(put("/scraps/{id}", alwaysPosting), myToken)).andExpect(status().isNoContent());

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(jsonPath("$.data[0].job_posting.id").value(Math.max(openPosting, alwaysPosting)))
                .andExpect(jsonPath("$.data[1].job_posting.id").value(Math.min(openPosting, alwaysPosting)));
    }

    @Test
    void 마감_공고도_목록에_나오고_status는_공고_표_값_그대로() throws Exception {
        for (Long posting : new Long[]{openPosting, closedPosting, expiredPosting, alwaysPosting}) {
            mvc.perform(auth(put("/scraps/{id}", posting), myToken)).andExpect(status().isNoContent());
        }

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[?(@.job_posting.id == %d)].job_posting.status", openPosting).value("open"))
                // 표에서 closed → 회색 카드
                .andExpect(jsonPath("$.data[?(@.job_posting.id == %d)].job_posting.status", closedPosting).value("closed"))
                // 마감일은 지났지만 아직 배치(2-03)가 안 돌아 표가 open → 공고 목록 · 상세와 똑같이 open
                .andExpect(jsonPath("$.data[?(@.job_posting.id == %d)].job_posting.status", expiredPosting).value("open"))
                .andExpect(jsonPath("$.data[?(@.job_posting.id == %d)].job_posting.status", alwaysPosting).value("open"))
                .andExpect(jsonPath("$.data[?(@.job_posting.id == %d)].job_posting.deadline", alwaysPosting).value((Object) null));
    }

    @Test
    void 공고_표의_status가_closed로_바뀌면_스크랩_목록도_closed() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", expiredPosting), myToken)).andExpect(status().isNoContent());

        jdbcTemplate.update("UPDATE job_postings SET status = 'closed' WHERE id = ?", expiredPosting);   // 2-03 배치가 하는 일

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(jsonPath("$.data[0].job_posting.status").value("closed"));
    }

    @Test
    void 목록에는_내_스크랩만_나옴() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());
        mvc.perform(auth(put("/scraps/{id}", closedPosting), otherToken)).andExpect(status().isNoContent());

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].job_posting.id").value(openPosting));
        mvc.perform(auth(get("/scraps"), otherToken))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].job_posting.id").value(closedPosting));
    }

    @Test
    void 공고가_지워지면_스크랩도_같이_사라짐() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", alwaysPosting), myToken)).andExpect(status().isNoContent());

        jdbcTemplate.update("DELETE FROM job_postings WHERE id = ?", alwaysPosting);   // ON DELETE CASCADE

        mvc.perform(auth(get("/scraps"), myToken))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // ───────── 공고 목록(2-10)과 연결 ─────────

    @Test
    void 담으면_공고_목록의_is_scrapped가_true_취소하면_false() throws Exception {
        mvc.perform(auth(put("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        mvc.perform(auth(get("/job-postings").param("q", "테스트뱅크").param("size", "50"), myToken))
                .andExpect(jsonPath("$.data[?(@.id == %d)].is_scrapped", openPosting).value(true));
        mvc.perform(auth(get("/job-postings").param("q", "테스트뱅크").param("size", "50"), otherToken))
                .andExpect(jsonPath("$.data[?(@.id == %d)].is_scrapped", openPosting).value(false));

        mvc.perform(auth(delete("/scraps/{id}", openPosting), myToken)).andExpect(status().isNoContent());

        mvc.perform(auth(get("/job-postings").param("q", "테스트뱅크").param("size", "50"), myToken))
                .andExpect(jsonPath("$.data[?(@.id == %d)].is_scrapped", openPosting).value(false));
    }

    // ───────── 로그인 ─────────

    @Test
    void 토큰이_없으면_세_API_모두_401() throws Exception {
        mvc.perform(get("/scraps"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mvc.perform(put("/scraps/{id}", openPosting)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/scraps/{id}", openPosting)).andExpect(status().isUnauthorized());

        assertThat(scrapCountOf(me)).isZero();
    }

    @Test
    void 토큰이_틀리면_401() throws Exception {
        mvc.perform(get("/scraps").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    // ───────── 도우미 ─────────

    private Long posting(String externalId, String title, Instant deadline, String closeType) {
        return jobPostings.save(JobPosting.builder()
                .company(company)
                .externalId(externalId)
                .url("https://example.com/" + externalId)
                .title(title)
                .deadline(deadline)
                .closeType(closeType)
                .postedAt(Instant.parse("2026-12-01T00:00:00Z"))
                .build()).getId();
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private long scrapCount(Long userId, Long postingId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM scraps WHERE user_id = ? AND job_posting_id = ?", Long.class, userId, postingId);
    }

    private long scrapCountOf(Long userId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM scraps WHERE user_id = ?", Long.class, userId);
    }

    private void setCreatedAt(Long userId, Long postingId, String instant) {
        jdbcTemplate.update("UPDATE scraps SET created_at = ?::timestamptz WHERE user_id = ? AND job_posting_id = ?",
                instant, userId, postingId);
    }

    private long maxPostingId() {
        return jdbcTemplate.queryForObject("SELECT COALESCE(MAX(id), 0) FROM job_postings", Long.class);
    }

    private long maxUserId() {
        return jdbcTemplate.queryForObject("SELECT COALESCE(MAX(id), 0) FROM users", Long.class);
    }
}
