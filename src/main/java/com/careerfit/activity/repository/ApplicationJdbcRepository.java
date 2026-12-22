package com.careerfit.activity.repository;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 지원 추가 (5-03). INSERT ... ON CONFLICT DO NOTHING 으로 넣어서,
 * 같은 공고를 동시에 추가해도 에러 없이 한 줄만 남고 나머지는 기존 번호를 찾아 409 + existing_id 를 줄 수 있다.
 * (UNIQUE 에러를 잡는 방식은 트랜잭션이 깨져서 기존 번호를 다시 읽을 수 없었다)
 */
@Repository
@RequiredArgsConstructor
public class ApplicationJdbcRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** 새로 넣었으면 그 번호, 이미 있어서 안 넣었으면 빈 값 */
    public Optional<Long> insertIfAbsent(Long userId, Long jobPostingId, String stage, Instant nextEventAt, Instant now) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("jobPostingId", jobPostingId)
                .addValue("stage", stage)
                .addValue("now", utc(now), Types.TIMESTAMP_WITH_TIMEZONE)
                .addValue("nextEventAt", utc(nextEventAt), Types.TIMESTAMP_WITH_TIMEZONE);
        return jdbc.query("""
                INSERT INTO applications (user_id, job_posting_id, stage, stage_updated_at, next_event_at)
                VALUES (:userId, :jobPostingId, :stage, :now, :nextEventAt)
                ON CONFLICT ON CONSTRAINT uq_applications_user_posting DO NOTHING
                RETURNING id
                """, params, (rs, rowNum) -> rs.getLong("id")).stream().findFirst();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
