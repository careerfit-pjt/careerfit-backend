package com.careerfit.recommend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 서버가 켜질 때 다시 계산할 회원 찾기 (5-01) */
@SpringBootTest
@Transactional
class RecalculationRepositoryTest {

    @Autowired
    RecalculationRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    Long positionId;
    int count;

    @BeforeEach
    void setUp() {
        Long companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-5-01-R', '가짜회사') RETURNING id
                """, Long.class);
        Long postingId = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title)
                VALUES (?, 'TEST-5-01-R-1', 'https://example.com/test', '가짜 공고') RETURNING id
                """, Long.class, companyId);
        positionId = jdbc.queryForObject("INSERT INTO positions (job_posting_id, name) VALUES (?, '가짜 부문') RETURNING id",
                Long.class, postingId);
    }

    @Test
    void 추천이_빠졌을_수_있는_회원만_찾는다() {
        Long noForm = insertUser(false);
        Long fresh = insertUser(true);
        recommend(fresh, null, "now()");
        Long neverCalculated = insertUser(true);
        Long formChanged = insertUser(true);
        recommend(formChanged, null, "now() - interval '1 hour'");
        Long primaryChanged = insertUser(true);
        Long resume = insertResume(primaryChanged, true);
        recommend(primaryChanged, null, "now()");   // 가입 폼으로 계산한 뒤 대표를 정함
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", resume, primaryChanged);
        Long resumeFresh = insertUser(true);
        Long current = insertResume(resumeFresh, true);
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", current, resumeFresh);
        recommend(resumeFresh, current, "now()");
        Long emptyPrimary = insertUser(true);   // 대표에 줄이 없으면 가입 폼 기준(null)이라 맞음
        Long empty = insertResume(emptyPrimary, false);
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", empty, emptyPrimary);
        recommend(emptyPrimary, null, "now()");

        assertThat(repository.findStaleUserIds())
                .contains(neverCalculated, formChanged, primaryChanged)
                .doesNotContain(noForm, fresh, resumeFresh, emptyPrimary);
    }

    @Test
    void 회원의_추천_부문_번호를_읽는다() {
        Long userId = insertUser(true);
        recommend(userId, null, "now()");

        assertThat(repository.findPositionIds(userId)).containsExactly(positionId);
        assertThat(repository.findPositionIds(insertUser(true))).isEmpty();
    }

    private Long insertUser(boolean withForm) {
        Long id = jdbc.queryForObject("INSERT INTO users (email, name, password_hash) VALUES (?, '가짜', 'x') RETURNING id",
                Long.class, "recalc-repo-" + count++ + "@test.careerfit");
        if (withForm) {
            jdbc.update("INSERT INTO user_profiles (user_id, updated_at) VALUES (?, now() - interval '30 minutes')", id);
        }
        return id;
    }

    private Long insertResume(Long userId, boolean withItems) {
        Long id = jdbc.queryForObject("INSERT INTO resumes (user_id, title) VALUES (?, '가짜') RETURNING id", Long.class, userId);
        if (withItems) {
            jdbc.update("INSERT INTO resume_items (resume_id, type, content) VALUES (?, 'skill', '가짜 줄')", id);
        }
        return id;
    }

    private void recommend(Long userId, Long resumeId, String createdAt) {
        jdbc.update("INSERT INTO recommendations (user_id, position_id, resume_id, score, reason, created_at) "
                + "VALUES (?, ?, ?, ?, 'recalculated', " + createdAt + ")", userId, positionId, resumeId, new BigDecimal("70"));
    }
}
