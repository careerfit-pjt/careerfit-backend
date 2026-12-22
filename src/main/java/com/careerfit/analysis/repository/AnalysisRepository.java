package com.careerfit.analysis.repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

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
 * 자세히 분석에 쓸 요건 · 이력서 줄 읽기와 결과 저장 (6-02).
 * 부문 · 요건 · 이력서 줄은 다른 기능의 표라 엔티티 없이 필요한 칸만 SQL 로 읽는다.
 */
@Repository
@RequiredArgsConstructor
public class AnalysisRepository {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private static final RowMapper<Line> LINE_MAPPER = (rs, rowNum) ->
            new Line(rs.getLong("id"), rs.getString("type"), rs.getString("content"));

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

    /** analyses 1줄. 면접 질문은 6-03 에서 채우고, 그 전까지는 DB 기본값(빈 목록) */
    public Long insertAnalysis(Long userId, Long positionId, Long resumeId, BigDecimal score) {
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId)
                .addValue("positionId", positionId)
                .addValue("resumeId", resumeId)
                .addValue("score", score);
        return jdbc.queryForObject("""
                INSERT INTO analyses (user_id, position_id, resume_id, score)
                VALUES (:userId, :positionId, :resumeId, :score)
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
                        .addValue("reason", v.reason()))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate("""
                INSERT INTO analysis_items (analysis_id, requirement_id, resume_item_id, verdict, reason)
                VALUES (:analysisId, :requirementId, :resumeItemId, :verdict, :reason)
                """, batch);
    }

    public Optional<AnalysisSummaryResponse> findSummary(Long analysisId) {
        String sql = """
                SELECT a.id, a.score, a.created_at,
                       p.id AS position_id, p.name AS position_name,
                       r.id AS resume_id, r.title AS resume_title,
                       (SELECT COUNT(*) FROM analysis_items i WHERE i.analysis_id = a.id) AS items_count
                FROM analyses a
                JOIN positions p ON p.id = a.position_id
                JOIN resumes r ON r.id = a.resume_id
                WHERE a.id = :id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("id", analysisId), (rs, rowNum) -> new AnalysisSummaryResponse(
                rs.getLong("id"),
                rs.getDouble("score"),   // NUMERIC(5,2) → 72.5
                new PositionRef(rs.getLong("position_id"), rs.getString("position_name")),
                new ResumeRef(rs.getLong("resume_id"), rs.getString("resume_title")),
                rs.getLong("items_count"),
                rs.getObject("created_at", OffsetDateTime.class).atZoneSameInstant(SEOUL).toOffsetDateTime()
        )).stream().findFirst();
    }
}
