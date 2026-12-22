package com.careerfit.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.resume.service.ResumeFileStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * DELETE /me 회원 탈퇴 (2-04). 진짜 DB + 디스크.
 * PDF 를 커밋 뒤에 지우는지 봐야 해서 @Transactional 을 붙이지 않고, 끝나면 만든 줄을 지운다
 */
@SpringBootTest
@AutoConfigureMockMvc
class WithdrawControllerTest {

    private static final String PASSWORD = "careerfit123!";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    ResumeFileStore fileStore;

    Long me;
    Long other;
    Long companyId;
    Long postingId;
    Long positionId;
    Long requirementId;
    Long myResume;
    Long otherResume;

    @BeforeEach
    void setUp() {
        long n = System.nanoTime();
        me = insertUser("withdraw-me-" + n);
        other = insertUser("withdraw-other-" + n);
        companyId = jdbc.queryForObject("INSERT INTO companies (saramin_company_id, name) VALUES (?, '가짜회사') RETURNING id",
                Long.class, "TEST-WD-" + n);
        postingId = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title)
                VALUES (?, ?, 'https://example.com/test', '가짜 공고') RETURNING id
                """, Long.class, companyId, "TEST-WD-" + n);
        positionId = jdbc.queryForObject("INSERT INTO positions (job_posting_id, name) VALUES (?, '가짜 부문') RETURNING id",
                Long.class, postingId);
        requirementId = jdbc.queryForObject(
                "INSERT INTO requirements (position_id, type, content) VALUES (?, 'required', '가짜 요건') RETURNING id",
                Long.class, positionId);
        myResume = fillEverything(me);
        otherResume = fillEverything(other);
    }

    @AfterEach
    void tearDown() {
        fileStore.delete(myResume);
        fileStore.delete(otherResume);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", me, other);
        jdbc.update("DELETE FROM job_postings WHERE id = ?", postingId);
        jdbc.update("DELETE FROM companies WHERE id = ?", companyId);
    }

    @Test
    void 탈퇴하면_204이고_내_데이터와_PDF가_모두_지워지고_남의_것은_그대로다() throws Exception {
        withdraw(jwtProvider.issue(me), PASSWORD)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(counts(me, myResume)).containsOnly(0L);
        assertThat(fileStore.open(myResume)).isEmpty();
        assertThat(counts(other, otherResume)).containsOnly(1L);
        assertThat(fileStore.open(otherResume)).isPresent();
        // 공고 쪽은 회원 것이 아니라 남는다
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM positions WHERE id = ?", Long.class, positionId)).isOne();
    }

    @Test
    void 탈퇴한_뒤_같은_토큰은_401() throws Exception {
        String token = jwtProvider.issue(me);
        withdraw(token, PASSWORD).andExpect(status().isNoContent());

        mvc.perform(get("/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
        withdraw(token, PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 비밀번호가_틀리면_400이고_아무것도_안_지운다() throws Exception {
        withdraw(jwtProvider.issue(me), "wrong-password!")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("WRONG_CURRENT_PASSWORD"));

        assertThat(counts(me, myResume)).containsOnly(1L);
        assertThat(fileStore.open(myResume)).isPresent();
    }

    @Test
    void 비밀번호를_안_보내면_400이고_칸별_메시지() throws Exception {
        mvc.perform(delete("/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(me))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.password").value("비밀번호를 입력해 주세요"));

        assertThat(counts(me, myResume)).containsOnly(1L);
    }

    @Test
    void 비밀번호가_글자가_아니면_400() throws Exception {
        mvc.perform(delete("/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(me))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":12345678}"))
                .andExpect(status().isBadRequest());

        assertThat(counts(me, myResume)).containsOnly(1L);
    }

    @Test
    void 토큰이_없으면_401() throws Exception {
        mvc.perform(delete("/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());

        assertThat(counts(me, myResume)).containsOnly(1L);
    }

    private ResultActions withdraw(String token, String password) throws Exception {
        return mvc.perform(delete("/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"" + password + "\"}"));
    }

    private Long insertUser(String name) {
        return jdbc.queryForObject("INSERT INTO users (email, name, password_hash) VALUES (?, ?, ?) RETURNING id",
                Long.class, name + "@test.careerfit", name, passwordEncoder.encode(PASSWORD));
    }

    /** 회원이 가질 수 있는 줄을 하나씩 다 만든다. 대표 이력서 번호를 돌려줌 */
    private Long fillEverything(Long userId) {
        jdbc.update("INSERT INTO user_profiles (user_id) VALUES (?)", userId);
        Long resumeId = jdbc.queryForObject("INSERT INTO resumes (user_id, title) VALUES (?, '이력서') RETURNING id",
                Long.class, userId);
        fileStore.save(resumeId, new ByteArrayInputStream("%PDF-1.7\n가짜".getBytes(StandardCharsets.UTF_8)));
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", resumeId, userId);
        Long itemId = jdbc.queryForObject(
                "INSERT INTO resume_items (resume_id, type, content) VALUES (?, 'skill', 'Java') RETURNING id",
                Long.class, resumeId);
        jdbc.update("INSERT INTO cover_letters (user_id, job_posting_id, title, content) VALUES (?, ?, '자소서', '본문')",
                userId, postingId);
        jdbc.update("INSERT INTO scraps (user_id, job_posting_id) VALUES (?, ?)", userId, postingId);
        jdbc.update("INSERT INTO applications (user_id, job_posting_id) VALUES (?, ?)", userId, postingId);
        jdbc.update("INSERT INTO recommendations (user_id, position_id, resume_id, score, reason) "
                + "VALUES (?, ?, ?, 70, 'recalculated')", userId, positionId, resumeId);
        Long analysisId = jdbc.queryForObject(
                "INSERT INTO analyses (user_id, position_id, resume_id, score) VALUES (?, ?, ?, 70) RETURNING id",
                Long.class, userId, positionId, resumeId);
        jdbc.update("INSERT INTO analysis_items (analysis_id, requirement_id, resume_item_id, verdict, reason) "
                + "VALUES (?, ?, ?, 'met', '근거')", analysisId, requirementId, itemId);
        return resumeId;
    }

    /** 회원 · 가입 폼 · 이력서 · 줄 · 자소서 · 스크랩 · 지원 · 추천 · 분석 · 분석 줄 개수 */
    private List<Long> counts(Long userId, Long resumeId) {
        return List.of(
                count("SELECT COUNT(*) FROM users WHERE id = ?", userId),
                count("SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", userId),
                count("SELECT COUNT(*) FROM resumes WHERE user_id = ?", userId),
                count("SELECT COUNT(*) FROM resume_items WHERE resume_id = ?", resumeId),
                count("SELECT COUNT(*) FROM cover_letters WHERE user_id = ?", userId),
                count("SELECT COUNT(*) FROM scraps WHERE user_id = ?", userId),
                count("SELECT COUNT(*) FROM applications WHERE user_id = ?", userId),
                count("SELECT COUNT(*) FROM recommendations WHERE user_id = ?", userId),
                count("SELECT COUNT(*) FROM analyses WHERE user_id = ?", userId),
                count("SELECT COUNT(*) FROM analysis_items i JOIN analyses a ON a.id = i.analysis_id WHERE a.user_id = ?", userId));
    }

    private long count(String sql, Long id) {
        return jdbc.queryForObject(sql, Long.class, id);
    }
}
