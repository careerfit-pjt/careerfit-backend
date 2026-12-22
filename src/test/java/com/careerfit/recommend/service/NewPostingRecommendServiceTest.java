package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.recommend.dto.PositionScore;
import com.careerfit.recommend.dto.ScoringResult;
import com.careerfit.recommend.dto.ScoringResult.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 DB 에 추천 줄이 저장되는 모양 확인 (5-05). 점수는 가짜로 정하고(4-03 은 따로 테스트), 회사 · 공고도 가짜 값 */
@SpringBootTest
@Transactional
class NewPostingRecommendServiceTest {

    @Autowired
    NewPostingRecommendService recommendService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    ScoringService scoringService;

    Long userId;
    Long resumeId;
    Long companyId;
    int count;

    @BeforeEach
    void setUp() {
        userId = insertUser();
        resumeId = jdbc.queryForObject("INSERT INTO resumes (user_id, title) VALUES (?, '가짜 이력서') RETURNING id",
                Long.class, userId);
        jdbc.update("INSERT INTO resume_items (resume_id, type, content) VALUES (?, 'skill', '가짜 줄')", resumeId);
        usePrimary(resumeId);
        companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-5-05-C', '가짜회사') RETURNING id
                """, Long.class);
    }

    @Test
    void 추천_최저_점수_이상만_new_posting으로_저장한다() {
        Long high = insertPosition(), edge = insertPosition(), low = insertPosition();
        scored(userId, resumeId, score(high, "82.35"), score(edge, "50.00"), score(low, "49.99"));

        Map<Long, List<Long>> remaining = recommendService.recommend(Map.of(userId, List.of(high, edge, low)));

        assertThat(remaining).isEmpty();
        assertThat(rows(userId)).containsExactly(
                high + " " + resumeId + " 82.35 new_posting",
                edge + " " + resumeId + " 50.00 new_posting");
    }

    @Test
    void 가입_폼으로_계산하면_이력서_번호는_비운다() {
        Long position = insertPosition();
        usePrimary(null);
        scored(userId, null, score(position, "70.00"));

        recommendService.recommend(Map.of(userId, List.of(position)));

        assertThat(rows(userId)).containsExactly(position + " null 70.00 new_posting");
    }

    @Test
    void 대표_이력서에_정리된_줄이_없으면_가입_폼_기준으로_저장한다() {
        Long position = insertPosition();
        jdbc.update("DELETE FROM resume_items WHERE resume_id = ?", resumeId);
        scored(userId, null, score(position, "70.00"));

        recommendService.recommend(Map.of(userId, List.of(position)));

        assertThat(rows(userId)).containsExactly(position + " null 70.00 new_posting");
    }

    @Test
    void 채점하는_사이_대표_이력서가_바뀌면_저장하지_않고_다시_할_것으로_남긴다() {
        Long position = insertPosition();
        given(scoringService.scorePositions(anyLong(), any())).willAnswer(invocation -> {
            usePrimary(null);
            return new ScoringResult(Status.SCORED, resumeId, List.of(score(position, "80.00")), List.of());
        });

        Map<Long, List<Long>> remaining = recommendService.recommend(Map.of(userId, List.of(position)));

        assertThat(remaining).isEqualTo(Map.of(userId, List.of(position)));
        assertThat(rows(userId)).isEmpty();
    }

    @Test
    void 다시_돌려도_알림으로_저장한_줄은_그대로다() {
        Long position = insertPosition();
        insertRecommendation(position, "61.00", "new_posting");
        OffsetDateTime before = createdAt(position);
        scored(userId, resumeId, score(position, "82.35"));

        recommendService.recommend(Map.of(userId, List.of(position)));

        assertThat(rows(userId)).containsExactly(position + " null 61.00 new_posting");
        assertThat(createdAt(position)).isEqualTo(before);
    }

    @Test
    void 다시_계산이_먼저_저장한_줄은_점수를_두고_알림으로_바꾼다() {
        Long position = insertPosition();
        insertRecommendation(position, "61.00", "recalculated");
        OffsetDateTime before = createdAt(position);
        scored(userId, resumeId, score(position, "82.35"));

        recommendService.recommend(Map.of(userId, List.of(position)));

        assertThat(rows(userId)).containsExactly(position + " null 61.00 new_posting");
        assertThat(createdAt(position)).isAfter(before);
    }

    @Test
    void 마감됐거나_마감일이_지났거나_숨긴_부문은_채점하지_않는다() {
        Long closed = insertPosition(), expired = insertPosition(), hidden = insertPosition(), open = insertPosition();
        jdbc.update("UPDATE job_postings SET status = 'closed' WHERE id = (SELECT job_posting_id FROM positions WHERE id = ?)", closed);
        jdbc.update("UPDATE job_postings SET deadline = now() - interval '1 minute' WHERE id = (SELECT job_posting_id FROM positions WHERE id = ?)", expired);
        jdbc.update("UPDATE job_postings SET deadline = now() + interval '1 day' WHERE id = (SELECT job_posting_id FROM positions WHERE id = ?)", open);
        jdbc.update("UPDATE positions SET is_active = FALSE WHERE id = ?", hidden);
        scored(userId, resumeId);

        recommendService.recommend(Map.of(userId, List.of(closed, expired, hidden, open)));
        verify(scoringService).scorePositions(userId, List.of(open));

        assertThat(recommendService.recommend(Map.of(userId, List.of(closed)))).isEmpty();
        verify(scoringService, never()).scorePositions(userId, List.of());
    }

    @Test
    void 채점하지_못한_것만_남기고_다른_회원은_계속한다() {
        Long ready = insertPosition(), pending = insertPosition();
        List<Long> both = List.of(ready, pending);
        Long embeddingPending = insertUser(), aiFailed = insertUser(), left = insertUser();
        given(scoringService.scorePositions(anyLong(), any())).willAnswer(invocation -> {
            long id = invocation.getArgument(0);
            if (id == embeddingPending) {
                return ScoringResult.notScored(Status.EMBEDDING_PENDING);
            }
            if (id == aiFailed) {
                throw new BusinessException(ErrorCode.AI_FAILED);
            }
            if (id == left) {
                return ScoringResult.notScored(Status.NO_PROFILE);
            }
            return new ScoringResult(Status.SCORED, resumeId, List.of(score(ready, "80.00")), List.of(pending));
        });

        Map<Long, List<Long>> remaining = recommendService.recommend(
                Map.of(embeddingPending, both, aiFailed, both, left, both, userId, both));

        assertThat(remaining).isEqualTo(Map.of(
                embeddingPending, both, aiFailed, both, userId, List.of(pending)));
        assertThat(rows(userId)).containsExactly(ready + " " + resumeId + " 80.00 new_posting");
    }

    private void usePrimary(Long resumeId) {
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", resumeId, userId);
    }

    private void scored(Long userId, Long resumeId, PositionScore... scores) {
        given(scoringService.scorePositions(anyLong(), any())).willReturn(
                new ScoringResult(Status.SCORED, resumeId, Stream.of(scores).toList(), List.of()));
    }

    private static PositionScore score(Long positionId, String score) {
        return new PositionScore(positionId, new BigDecimal(score));
    }

    private Long insertUser() {
        return jdbc.queryForObject("""
                INSERT INTO users (email, name, password_hash) VALUES (?, '가짜회원', 'x') RETURNING id
                """, Long.class, "new-posting-" + count++ + "@test.careerfit");
    }

    private Long insertPosition() {
        Long postingId = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title)
                VALUES (?, ?, 'https://example.com/test', '가짜 공고') RETURNING id
                """, Long.class, companyId, "TEST-5-05-" + count++);
        return jdbc.queryForObject("INSERT INTO positions (job_posting_id, name) VALUES (?, '가짜 부문') RETURNING id",
                Long.class, postingId);
    }

    private void insertRecommendation(Long positionId, String score, String reason) {
        jdbc.update("""
                INSERT INTO recommendations (user_id, position_id, score, reason, created_at)
                VALUES (?, ?, ?, ?, now() - interval '1 hour')
                """, userId, positionId, new BigDecimal(score), reason);
    }

    /** "부문 이력서 점수 이유" */
    private List<String> rows(Long userId) {
        return jdbc.query("SELECT * FROM recommendations WHERE user_id = ? ORDER BY position_id",
                (rs, rowNum) -> rs.getLong("position_id") + " " + rs.getObject("resume_id") + " "
                        + rs.getBigDecimal("score") + " " + rs.getString("reason"), userId);
    }

    private OffsetDateTime createdAt(Long positionId) {
        return jdbc.queryForObject("SELECT created_at FROM recommendations WHERE user_id = ? AND position_id = ?",
                OffsetDateTime.class, userId, positionId);
    }
}
