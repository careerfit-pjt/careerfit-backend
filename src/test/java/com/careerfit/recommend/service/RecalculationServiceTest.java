package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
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

/** 진짜 DB 에 다시 계산한 추천 줄이 맞춰지는 모양 확인 (5-01). 점수는 가짜로 정한다(4-03 은 따로 테스트) */
@SpringBootTest
@Transactional
class RecalculationServiceTest {

    @Autowired
    RecalculationService recalculationService;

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
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, name, password_hash) VALUES ('recalc@test.careerfit', '가짜회원', 'x') RETURNING id
                """, Long.class);
        resumeId = jdbc.queryForObject("INSERT INTO resumes (user_id, title) VALUES (?, '가짜 이력서') RETURNING id",
                Long.class, userId);
        jdbc.update("INSERT INTO resume_items (resume_id, type, content) VALUES (?, 'skill', '가짜 줄')", resumeId);
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", resumeId, userId);
        companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-5-01-C', '가짜회사') RETURNING id
                """, Long.class);
    }

    @Test
    void 추천_최저_점수_이상만_recalculated로_저장한다() {
        Long high = insertPosition(), edge = insertPosition(), low = insertPosition();
        scored(List.of(), score(high, "82.35"), score(edge, "50.00"), score(low, "49.99"));

        assertThat(recalculationService.recalculate(userId)).isTrue();

        assertThat(rows()).containsExactly(
                high + " " + resumeId + " 82.35 recalculated",
                edge + " " + resumeId + " 50.00 recalculated");
    }

    @Test
    void 있던_recalculated_줄은_점수_이력서_시각을_새로_쓴다() {
        Long position = insertPosition();
        insertRecommendation(position, null, "61.00", "recalculated");
        OffsetDateTime before = createdAt(position);
        scored(List.of(), score(position, "82.35"));

        recalculationService.recalculate(userId);

        assertThat(rows()).containsExactly(position + " " + resumeId + " 82.35 recalculated");
        assertThat(createdAt(position)).isAfter(before);
    }

    @Test
    void 있던_new_posting_줄은_점수_이력서만_바꾸고_이유와_시각은_그대로다() {
        Long position = insertPosition();
        insertRecommendation(position, null, "61.00", "new_posting");
        OffsetDateTime before = createdAt(position);
        scored(List.of(), score(position, "82.35"));

        recalculationService.recalculate(userId);

        assertThat(rows()).containsExactly(position + " " + resumeId + " 82.35 new_posting");
        assertThat(createdAt(position)).isEqualTo(before);   // 바뀌면 읽은 알림이 다시 울린다
    }

    @Test
    void 이번에_추천하지_않은_줄은_지우고_좌표가_덜_채워진_부문의_줄은_남긴다() {
        Long kept = insertPosition(), dropped = insertPosition(), lowNow = insertPosition(), pending = insertPosition();
        insertRecommendation(kept, null, "70.00", "recalculated");
        insertRecommendation(dropped, null, "70.00", "new_posting");   // 조건에서 빠짐 (채점 결과에 없음)
        insertRecommendation(lowNow, null, "70.00", "recalculated");
        insertRecommendation(pending, null, "70.00", "new_posting");
        scored(List.of(pending), score(kept, "75.00"), score(lowNow, "40.00"));

        recalculationService.recalculate(userId);

        assertThat(rows()).containsExactly(
                kept + " " + resumeId + " 75.00 recalculated",
                pending + " null 70.00 new_posting");
    }

    @Test
    void 계산하는_사이_새_공고_배치가_넣은_줄은_지우지_않는다() {
        Long old = insertPosition(), fresh = insertPosition();
        insertRecommendation(old, null, "70.00", "recalculated");
        given(scoringService.scoreAll(anyLong())).willAnswer(invocation -> {
            insertRecommendation(fresh, resumeId, "90.00", "new_posting");   // 배치(5-05)가 그사이 저장
            return new ScoringResult(Status.SCORED, resumeId, List.of(), List.of());
        });

        recalculationService.recalculate(userId);

        assertThat(rows()).containsExactly(fresh + " " + resumeId + " 90.00 new_posting");
    }

    @Test
    void 좌표가_아직_없으면_아무것도_안_건드리고_다시_할_것으로_알린다() {
        Long position = insertPosition();
        insertRecommendation(position, null, "70.00", "recalculated");
        given(scoringService.scoreAll(anyLong())).willReturn(ScoringResult.notScored(Status.EMBEDDING_PENDING));

        assertThat(recalculationService.recalculate(userId)).isFalse();
        assertThat(rows()).containsExactly(position + " null 70.00 recalculated");
    }

    @Test
    void 가입_폼이_없으면_할_일이_없어서_끝낸다() {
        given(scoringService.scoreAll(anyLong())).willReturn(ScoringResult.notScored(Status.NO_PROFILE));

        assertThat(recalculationService.recalculate(userId)).isTrue();
        assertThat(rows()).isEmpty();
    }

    @Test
    void 계산하는_사이_대표_이력서가_바뀌면_저장하지_않고_다시_할_것으로_알린다() {
        Long position = insertPosition(), stale = insertPosition();
        insertRecommendation(stale, null, "70.00", "recalculated");
        given(scoringService.scoreAll(anyLong())).willAnswer(invocation -> {
            jdbc.update("UPDATE users SET primary_resume_id = NULL WHERE id = ?", userId);
            return new ScoringResult(Status.SCORED, resumeId, List.of(score(position, "80.00")), List.of());
        });

        assertThat(recalculationService.recalculate(userId)).isFalse();
        assertThat(rows()).containsExactly(stale + " null 70.00 recalculated");
    }

    @Test
    void 가입_폼으로_계산하면_이력서_번호를_비운다() {
        Long position = insertPosition();
        jdbc.update("UPDATE users SET primary_resume_id = NULL WHERE id = ?", userId);
        given(scoringService.scoreAll(anyLong())).willReturn(
                new ScoringResult(Status.SCORED, null, List.of(score(position, "70.00")), List.of()));

        assertThat(recalculationService.recalculate(userId)).isTrue();
        assertThat(rows()).containsExactly(position + " null 70.00 recalculated");
    }

    @Test
    void AI_서버가_꺼져_있으면_그대로_던지고_아무것도_안_건드린다() {
        Long position = insertPosition();
        insertRecommendation(position, null, "70.00", "recalculated");
        given(scoringService.scoreAll(anyLong())).willThrow(new BusinessException(ErrorCode.AI_FAILED));

        assertThatThrownBy(() -> recalculationService.recalculate(userId)).isInstanceOf(BusinessException.class);
        assertThat(rows()).containsExactly(position + " null 70.00 recalculated");
    }

    private void scored(List<Long> pending, PositionScore... scores) {
        given(scoringService.scoreAll(anyLong())).willReturn(
                new ScoringResult(Status.SCORED, resumeId, Stream.of(scores).toList(), pending));
    }

    private static PositionScore score(Long positionId, String score) {
        return new PositionScore(positionId, new BigDecimal(score));
    }

    private Long insertPosition() {
        Long postingId = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title)
                VALUES (?, ?, 'https://example.com/test', '가짜 공고') RETURNING id
                """, Long.class, companyId, "TEST-5-01-" + count++);
        return jdbc.queryForObject("INSERT INTO positions (job_posting_id, name) VALUES (?, '가짜 부문') RETURNING id",
                Long.class, postingId);
    }

    private void insertRecommendation(Long positionId, Long resumeId, String score, String reason) {
        jdbc.update("""
                INSERT INTO recommendations (user_id, position_id, resume_id, score, reason, created_at)
                VALUES (?, ?, ?, ?, ?, now() - interval '1 hour')
                """, userId, positionId, resumeId, new BigDecimal(score), reason);
    }

    /** "부문 이력서 점수 이유" */
    private List<String> rows() {
        return jdbc.query("SELECT * FROM recommendations WHERE user_id = ? ORDER BY position_id",
                (rs, rowNum) -> rs.getLong("position_id") + " " + rs.getObject("resume_id") + " "
                        + rs.getBigDecimal("score") + " " + rs.getString("reason"), userId);
    }

    private OffsetDateTime createdAt(Long positionId) {
        return jdbc.queryForObject("SELECT created_at FROM recommendations WHERE user_id = ? AND position_id = ?",
                OffsetDateTime.class, userId, positionId);
    }
}
