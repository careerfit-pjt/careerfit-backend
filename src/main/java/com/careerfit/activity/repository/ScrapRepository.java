package com.careerfit.activity.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import com.careerfit.activity.dto.ScrapResponse;
import com.careerfit.activity.dto.ScrapResponse.CompanyRef;
import com.careerfit.activity.dto.ScrapResponse.PostingRef;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 스크랩 표(scraps) 읽고 쓰기 (5-07).
 * 표의 PK 가 (user_id, job_posting_id) 두 칸이고 id 칸이 없어서, 엔티티 없이 SQL 로 바로 다룬다.
 * - 담기는 INSERT ... ON CONFLICT DO NOTHING 한 줄이라 같은 공고를 두 번(동시에) 담아도 줄이 하나만 남는다
 */
@Repository
@RequiredArgsConstructor
public class ScrapRepository {

    private static final ZoneId RESPONSE_ZONE = ZoneId.of("Asia/Seoul");

    private final NamedParameterJdbcTemplate jdbc;

    /** 담기. 새로 담겼으면 true, 이미 있어서 그대로면 false */
    public boolean add(Long userId, Long jobPostingId) {
        int inserted = jdbc.update("""
                INSERT INTO scraps (user_id, job_posting_id)
                VALUES (:userId, :jobPostingId)
                ON CONFLICT (user_id, job_posting_id) DO NOTHING
                """, ids(userId, jobPostingId));
        return inserted == 1;
    }

    /** 취소. 지운 줄이 있으면 true, 원래 없었으면 false */
    public boolean remove(Long userId, Long jobPostingId) {
        int deleted = jdbc.update("""
                DELETE FROM scraps
                WHERE user_id = :userId AND job_posting_id = :jobPostingId
                """, ids(userId, jobPostingId));
        return deleted == 1;
    }


    /**
     * 내 스크랩 전체. 최근에 담은 것이 먼저 (같은 시각이면 공고 번호 큰 것 먼저 → 순서가 흔들리지 않음).
     * 마감 공고도 빼지 않는다. 표의 status 가 closed 이거나, 아직 open 이어도 마감일(now 기준)이 지났으면 closed 로 보낸다.
     */
    public List<ScrapResponse> findAllByUserId(Long userId, Instant now) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("now", now.atOffset(ZoneOffset.UTC));

        return jdbc.query("""
                SELECT s.created_at,
                       jp.id, jp.title, jp.deadline,
                       CASE WHEN jp.status = 'closed' OR jp.deadline < :now THEN 'closed' ELSE 'open' END AS status,
                       c.id AS company_id, c.name AS company_name
                FROM scraps s
                JOIN job_postings jp ON jp.id = s.job_posting_id
                JOIN companies c ON c.id = jp.company_id
                WHERE s.user_id = :userId
                ORDER BY s.created_at DESC, jp.id DESC
                """, params, (rs, rowNum) -> toResponse(rs));
    }

    private static MapSqlParameterSource ids(Long userId, Long jobPostingId) {
        return new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("jobPostingId", jobPostingId);
    }

    private static ScrapResponse toResponse(ResultSet rs) throws SQLException {
        PostingRef posting = new PostingRef(
                rs.getLong("id"),
                rs.getString("title"),
                toSeoul(rs.getObject("deadline", OffsetDateTime.class)),
                rs.getString("status"),
                new CompanyRef(rs.getLong("company_id"), rs.getString("company_name"))
        );
        return new ScrapResponse(posting, toSeoul(rs.getObject("created_at", OffsetDateTime.class)));
    }

    private static OffsetDateTime toSeoul(OffsetDateTime time) {
        return time == null ? null : time.atZoneSameInstant(RESPONSE_ZONE).toOffsetDateTime();
    }
}
