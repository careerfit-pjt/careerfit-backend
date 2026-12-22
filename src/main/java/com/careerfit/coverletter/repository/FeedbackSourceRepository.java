package com.careerfit.coverletter.repository;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 자소서 첨삭(6-05)에 쓸 부문 · 가입 폼 태그 읽기와 첨삭 결과 저장.
 * 부문 · 가입 폼은 다른 기능의 표라 엔티티 없이 필요한 칸만 SQL 로 읽는다.
 */
@Repository
@RequiredArgsConstructor
public class FeedbackSourceRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** 숨기지 않은 부문과 그 부문의 숨기지 않은 요건 수 (번호 순) */
    public List<PositionCandidate> findActivePositions(Long jobPostingId) {
        return jdbc.query("""
                SELECT p.id, p.name, COUNT(r.id) AS requirement_count
                FROM positions p
                LEFT JOIN requirements r ON r.position_id = p.id AND r.is_active
                WHERE p.job_posting_id = :jobPostingId AND p.is_active
                GROUP BY p.id, p.name
                ORDER BY p.id
                """, new MapSqlParameterSource("jobPostingId", jobPostingId),
                (rs, rowNum) -> new PositionCandidate(rs.getLong("id"), rs.getString("name"),
                        rs.getInt("requirement_count")));
    }

    /** 부문 이름. 숨긴 부문이어도 첨삭 기준이었으므로 보여 준다. 없으면 empty */
    public Optional<String> findPositionName(Long positionId) {
        return jdbc.queryForList("SELECT name FROM positions WHERE id = :id",
                new MapSqlParameterSource("id", positionId), String.class).stream().findFirst();
    }

    /**
     * 대표 이력서가 없을 때 대신 보낼 가입 폼 내용 (이력서 줄과 같은 type 이름, id 는 null).
     * 가입 폼을 안 끝냈으면 빈 목록
     */
    public List<Line> findProfileLines(Long userId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT career_years, education_level,
                       array_to_string(skills, CHR(31)) AS skills,
                       array_to_string(certificates, CHR(31)) AS certificates
                FROM user_profiles WHERE user_id = :userId
                """, new MapSqlParameterSource("userId", userId));
        List<Line> lines = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (row.get("career_years") instanceof Integer years && years > 0) {
                lines.add(new Line(null, "career", "경력 " + years + "년"));
            }
            if (row.get("education_level") instanceof String level && !level.isBlank()) {
                lines.add(new Line(null, "education", level));
            }
            addTags(lines, "skill", (String) row.get("skills"));
            addTags(lines, "certificate", (String) row.get("certificates"));
        }
        return lines;
    }

    /**
     * 첨삭 결과 저장. 첨삭하는 동안 본문이 바뀌었거나 자소서가 지워졌으면 저장하지 않고 0.
     * updated_at 은 회원이 고친 시각이라 건드리지 않는다 (feedback_at 이 더 늦으면 "첨삭이 최신")
     */
    public int saveFeedback(Long id, Long userId, String sentContent, Long positionId, String feedback, Instant now) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("userId", userId)
                .addValue("content", sentContent)
                .addValue("positionId", positionId)
                .addValue("feedback", feedback)
                .addValue("now", now.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE);
        return jdbc.update("""
                UPDATE cover_letters
                SET feedback = :feedback, feedback_at = :now, position_id = :positionId
                WHERE id = :id AND user_id = :userId AND content = :content
                """, params);
    }

    private static void addTags(List<Line> lines, String type, String joined) {
        if (joined == null || joined.isEmpty()) {
            return;
        }
        for (String tag : joined.split("\u001f")) {
            lines.add(new Line(null, type, tag));
        }
    }

    /** 첨삭 기준 부문 후보 */
    public record PositionCandidate(Long id, String name, int requirementCount) {
    }
}
