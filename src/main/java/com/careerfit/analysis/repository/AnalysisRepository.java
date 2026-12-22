package com.careerfit.analysis.repository;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import com.careerfit.analysis.dto.AnalysisDetailResponse;
import com.careerfit.analysis.dto.AnalysisDetailResponse.Item;
import com.careerfit.analysis.dto.AnalysisDetailResponse.RequirementRef;
import com.careerfit.analysis.dto.AnalysisDetailResponse.ResumeItemRef;
import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.analysis.dto.AnalysisSummaryResponse.PositionRef;
import com.careerfit.analysis.dto.AnalysisSummaryResponse.ResumeRef;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

/**
 * 자세히 분석에 쓸 요건 · 이력서 줄 읽기와 결과 저장 (6-02), 결과 조회 (6-03).
 * 부문 · 요건 · 이력서 줄은 다른 기능의 표라 엔티티 없이 필요한 칸만 SQL 로 읽는다.
 */
@Repository
@RequiredArgsConstructor
public class AnalysisRepository {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private static final RowMapper<Line> LINE_MAPPER = (rs, rowNum) ->
            new Line(rs.getLong("id"), rs.getString("type"), rs.getString("content"));

    /** 뒤에 WHERE 를 붙여 쓴다 */
    private static final String SUMMARY_SQL = """
            SELECT a.id, a.score, a.created_at,
                   p.id AS position_id, p.name AS position_name,
                   r.id AS resume_id, r.title AS resume_title,
                   (SELECT COUNT(*) FROM analysis_items i WHERE i.analysis_id = a.id) AS items_count
            FROM analyses a
            JOIN positions p ON p.id = a.position_id
            JOIN resumes r ON r.id = a.resume_id
            """;

    private static final RowMapper<AnalysisSummaryResponse> SUMMARY_MAPPER = (rs, rowNum) ->
            new AnalysisSummaryResponse(
                    rs.getLong("id"),
                    rs.getDouble("score"),   // NUMERIC(5,2) → 72.5
                    new PositionRef(rs.getLong("position_id"), rs.getString("position_name")),
                    new ResumeRef(rs.getLong("resume_id"), rs.getString("resume_title")),
                    rs.getLong("items_count"),
                    rs.getObject("created_at", OffsetDateTime.class).atZoneSameInstant(SEOUL).toOffsetDateTime());

    private final NamedParameterJdbcTemplate jdbc;

    /** 숨기지 않은 부문의 이름. 없거나 숨긴 부문이면 empty */
    public Optional<String> findActivePositionName(Long positionId) {
        return jdbc.queryForList("SELECT name FROM positions WHERE id = :id AND is_active",
                new MapSqlParameterSource("id", positionId), String.class).stream().findFirst();
    }

    /** 숨기지 않은 요건 (공고 상세와 같은 순서) */
    public List<Line> findActiveRequirements(Long positionId) {
        return jdbc.query("""
                SELECT id, type, content FROM requirements
                WHERE position_id = :positionId AND is_active
                ORDER BY id
                """, new MapSqlParameterSource("positionId", positionId), LINE_MAPPER);
    }

    public List<Line> findResumeItems(Long resumeId) {
        return jdbc.query("SELECT id, type, content FROM resume_items WHERE resume_id = :resumeId ORDER BY id",
                new MapSqlParameterSource("resumeId", resumeId), LINE_MAPPER);
    }

    /** analyses 1줄. 면접 질문은 글자 배열로 넘기고 DB 가 jsonb 배열로 바꾼다 */
    public Long insertAnalysis(Long userId, Long positionId, Long resumeId, BigDecimal score,
                               List<String> interviewQuestions) {
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId)
                .addValue("positionId", positionId)
                .addValue("resumeId", resumeId)
                .addValue("score", score)
                .addValue("questions", interviewQuestions.toArray(String[]::new), Types.ARRAY, "text");
        return jdbc.queryForObject("""
                INSERT INTO analyses (user_id, position_id, resume_id, score, interview_questions)
                VALUES (:userId, :positionId, :resumeId, :score, to_jsonb(CAST(:questions AS text[])))
                RETURNING id
                """, params, Long.class);
    }

    /** 요건마다 1줄. 같은 요건이 두 번 들어오면 UNIQUE (analysis_id, requirement_id) 에 걸려 전부 취소된다 */
    public void insertItems(Long analysisId, List<Verdict> verdicts) {
        SqlParameterSource[] batch = verdicts.stream()
                .map(v -> new MapSqlParameterSource("analysisId", analysisId)
                        .addValue("requirementId", v.requirementId())
                        .addValue("resumeItemId", v.resumeItemId())
                        .addValue("verdict", v.verdict())
                        .addValue("reason", v.reason())
                        .addValue("checkable", v.checkable()))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate("""
                INSERT INTO analysis_items (analysis_id, requirement_id, resume_item_id, verdict, reason, checkable)
                VALUES (:analysisId, :requirementId, :resumeItemId, :verdict, :reason, :checkable)
                """, batch);
    }

    public Optional<AnalysisSummaryResponse> findSummary(Long analysisId) {
        return jdbc.query(SUMMARY_SQL + "WHERE a.id = :id", new MapSqlParameterSource("id", analysisId),
                SUMMARY_MAPPER).stream().findFirst();
    }

    /** 내 분석 기록, 최근 것부터 (6-03). positionId 가 null 이면 모든 부문 */
    public List<AnalysisSummaryResponse> findSummaries(Long userId, Long positionId) {
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId);
        String where = "WHERE a.user_id = :userId ";
        if (positionId != null) {
            where += "AND a.position_id = :positionId ";
            params.addValue("positionId", positionId);
        }
        return jdbc.query(SUMMARY_SQL + where + "ORDER BY a.created_at DESC, a.id DESC", params, SUMMARY_MAPPER);
    }

    /** 누구의 분석인지. 없는 분석이면 empty */
    public Optional<Long> findOwnerId(Long analysisId) {
        return jdbc.queryForList("SELECT user_id FROM analyses WHERE id = :id",
                new MapSqlParameterSource("id", analysisId), Long.class).stream().findFirst();
    }

    /** 요약 + 요건별 판정 + 면접 질문 (6-03) */
    public Optional<AnalysisDetailResponse> findDetail(Long analysisId) {
        return findSummary(analysisId).map(summary ->
                AnalysisDetailResponse.of(summary, findItems(analysisId), findInterviewQuestions(analysisId)));
    }

    /**
     * 요건 순서는 공고 상세와 같다. 분석한 뒤에 숨긴 요건도 그대로 보여 준다 (is_active 로 거르지 않음).
     * 근거 줄이 지워졌으면 resume_item_id 가 NULL 이 되므로 LEFT JOIN
     */
    private List<Item> findItems(Long analysisId) {
        String sql = """
                SELECT i.verdict, i.checkable, i.reason,
                       q.id AS requirement_id, q.type, q.content, q.is_active,
                       r.id AS resume_item_id, r.content AS resume_item_content
                FROM analysis_items i
                JOIN requirements q ON q.id = i.requirement_id
                LEFT JOIN resume_items r ON r.id = i.resume_item_id
                WHERE i.analysis_id = :id
                ORDER BY q.id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("id", analysisId), (rs, rowNum) -> {
            Long resumeItemId = rs.getObject("resume_item_id", Long.class);
            return new Item(
                    rs.getString("verdict"),
                    rs.getBoolean("checkable"),
                    new RequirementRef(rs.getLong("requirement_id"), rs.getString("type"), rs.getString("content"),
                            rs.getBoolean("is_active")),
                    resumeItemId == null ? null
                            : new ResumeItemRef(resumeItemId, rs.getString("resume_item_content")),
                    rs.getString("reason"));
        });
    }

    /** jsonb 배열을 DB 가 한 줄씩 풀어 준다 (저장한 순서 그대로) */
    private List<String> findInterviewQuestions(Long analysisId) {
        return jdbc.queryForList("""
                SELECT q.question
                FROM analyses a, jsonb_array_elements_text(a.interview_questions) WITH ORDINALITY AS q(question, n)
                WHERE a.id = :id
                ORDER BY q.n
                """, new MapSqlParameterSource("id", analysisId), String.class);
    }
}
