package com.careerfit.resume.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import com.careerfit.resume.dto.ResumeSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 이력서 목록 · 한 개 조회 (2-08).
 * is_primary(users 와 비교)와 items_count(resume_items 개수)를 한 쿼리로 붙이려고 SQL 로 쓴다.
 * resume_items 엔티티는 3-04(효은님)에서 만들므로 여기서는 표만 센다.
 */
@Repository
@RequiredArgsConstructor
public class ResumeQueryRepository {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private static final String SELECT = """
            SELECT r.id, r.title, r.file_url, r.created_at, r.ocr,
                   (u.primary_resume_id IS NOT NULL AND u.primary_resume_id = r.id) AS is_primary,
                   (SELECT COUNT(*) FROM resume_items i WHERE i.resume_id = r.id) AS items_count
            FROM resumes r
            JOIN users u ON u.id = r.user_id
            WHERE r.user_id = :userId
            """;

    private final NamedParameterJdbcTemplate jdbc;

    /** 최근에 올린 것부터 (같은 시각이면 번호 큰 것부터) */
    public List<ResumeSummaryResponse> findAllByUser(Long userId) {
        return jdbc.query(SELECT + " ORDER BY r.created_at DESC, r.id DESC",
                new MapSqlParameterSource("userId", userId), ResumeQueryRepository::toSummary);
    }

    public Optional<ResumeSummaryResponse> findOne(Long userId, Long resumeId) {
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId).addValue("resumeId", resumeId);
        return jdbc.query(SELECT + " AND r.id = :resumeId", params, ResumeQueryRepository::toSummary)
                .stream().findFirst();
    }

    private static ResumeSummaryResponse toSummary(ResultSet rs, int rowNum) throws SQLException {
        return new ResumeSummaryResponse(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getString("file_url"),
                rs.getBoolean("is_primary"),
                rs.getLong("items_count"),
                rs.getObject("created_at", OffsetDateTime.class).atZoneSameInstant(SEOUL).toOffsetDateTime(),
                rs.getBoolean("ocr"));
    }
}
