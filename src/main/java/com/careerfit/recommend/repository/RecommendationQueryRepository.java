package com.careerfit.recommend.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.careerfit.recommend.dto.RecommendationPageResponse.Basis;
import com.careerfit.recommend.dto.RecommendationResponse;
import com.careerfit.recommend.dto.RecommendationResponse.CompanyRef;
import com.careerfit.recommend.dto.RecommendationResponse.JobPostingRef;
import com.careerfit.recommend.dto.RecommendationResponse.PositionRef;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 추천 목록 읽기 (5-02). 추천 줄은 4-03 · 5-01 · 5-05 가 채우고, 여기서는 읽기만 한다.
 * 마감 공고(status 가 closed 이거나, 마감 처리 전이라도 마감일이 지남)와 숨긴 부문은 거른다.
 */
@Repository
@RequiredArgsConstructor
public class RecommendationQueryRepository {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private static final String VISIBLE = """
            FROM recommendations r
            JOIN positions ps ON ps.id = r.position_id AND ps.is_active
            JOIN job_postings jp ON jp.id = ps.job_posting_id
                 AND jp.status = 'open' AND (jp.deadline IS NULL OR jp.deadline >= :now)
            JOIN companies c ON c.id = jp.company_id
            WHERE r.user_id = :userId
            """;

    /**
     * 요건이 정리된 부문인지. 분석(6-02 NO_REQUIREMENTS)과 같은 기준: 살아 있는 요건이 하나라도 있음.
     * 본문을 못 나눈 공고(이미지 공고 등)는 부문만 있고 요건이 없어 점수가 부문 이름으로만 매겨진다
     */
    private static final String HAS_REQUIREMENTS =
            "EXISTS (SELECT 1 FROM requirements q WHERE q.position_id = ps.id AND q.is_active)";

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * 요건이 정리된 부문 먼저 (눌러 봐도 요건 판정 · 분석이 안 되는 추천이 위에 오지 않게),
     * 그 안에서 점수 높은 순, 같으면 최근 추천 · 부문 번호 순. 점수 값과 저장은 그대로, 보여 주는 순서만
     */
    public List<RecommendationResponse> findPage(Long userId, Instant now, int size, int offset) {
        return jdbc.query("""
                SELECT r.score, r.reason, r.created_at, ps.id AS position_id, ps.name AS position_name,
                       jp.id AS job_posting_id, jp.title, jp.deadline, c.id AS company_id, c.name AS company_name,
                       """ + HAS_REQUIREMENTS + """
                 AS has_requirements
                """ + VISIBLE + """
                ORDER BY has_requirements DESC, r.score DESC, r.created_at DESC, ps.id
                LIMIT :size OFFSET :offset
                """, params(userId, now).addValue("size", size).addValue("offset", offset),
                (rs, rowNum) -> new RecommendationResponse(
                        rs.getDouble("score"),   // NUMERIC(5,2) → 86.5
                        rs.getString("reason"),
                        new PositionRef(rs.getLong("position_id"), rs.getString("position_name")),
                        new JobPostingRef(rs.getLong("job_posting_id"), rs.getString("title"), seoul(rs, "deadline")),
                        new CompanyRef(rs.getLong("company_id"), rs.getString("company_name")),
                        seoul(rs, "created_at"),
                        rs.getBoolean("has_requirements")));
    }

    public long count(Long userId, Instant now) {
        return jdbc.queryForObject("SELECT COUNT(*) " + VISIBLE, params(userId, now), Long.class);
    }

    /**
     * 가장 최근 추천이 쓴 이력서. 다시 계산(5-01)은 회원의 추천을 한 번에 새로 만들어서 줄마다 같다.
     * 가입 폼 기준(resume_id 가 null)이거나 추천이 없으면 empty
     */
    public Optional<Basis> findBasis(Long userId) {
        return jdbc.query("""
                SELECT res.id, res.title
                FROM recommendations r
                JOIN resumes res ON res.id = r.resume_id
                WHERE r.user_id = :userId
                  AND r.created_at = (SELECT MAX(created_at) FROM recommendations WHERE user_id = :userId)
                ORDER BY res.id
                LIMIT 1
                """, new MapSqlParameterSource("userId", userId),
                (rs, rowNum) -> new Basis(rs.getLong("id"), rs.getString("title"))).stream().findFirst();
    }

    private static MapSqlParameterSource params(Long userId, Instant now) {
        return new MapSqlParameterSource("userId", userId)
                .addValue("now", now.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE);
    }

    private static OffsetDateTime seoul(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.atZoneSameInstant(SEOUL).toOffsetDateTime();
    }
}
