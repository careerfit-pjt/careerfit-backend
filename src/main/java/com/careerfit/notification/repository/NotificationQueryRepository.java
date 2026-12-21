package com.careerfit.notification.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.careerfit.notification.dto.NotificationResponse;
import com.careerfit.notification.dto.NotificationResponse.PostingRef;
import com.careerfit.notification.dto.NotificationResponse.Ref;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 알림 센터 조회 · 모두 읽음 (5-06).
 * 알림 표는 따로 없다. recommendations 중 아래 조건에 맞는 줄이 알림이다.
 * - reason = 'new_posting' (새 공고 배치 5-05 가 만든 줄. 다시 계산(recalculated)은 알림 아님)
 * - 알림 켬 (user_profiles.alert_enabled)
 * - 점수 ≥ 기준 점수 (user_profiles.alert_min_score)
 * - 숨기지 않은 부문 (positions.is_active. 다시 정리해서 사라진 부문은 추천 · 알림에 안 씀, ERD)
 * 🔔 숫자는 여기에 "마지막 확인(users.last_checked_at) 뒤에 생긴 줄" 조건이 더 붙는다.
 * 알림 설정은 저장해 두지 않고 셀 때마다 user_profiles 와 비교하므로, 끄거나 기준을 바꾸면 바로 반영된다.
 * 가입 폼(user_profiles)이 없는 회원은 JOIN 에서 빠져서 알림 0개.
 */
@Repository
@RequiredArgsConstructor
public class NotificationQueryRepository {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 알림 조건 (읽음 여부 빼고). r = recommendations, p = user_profiles, pos = positions */
    private static final String IS_ALERT = """
            r.reason = 'new_posting'
              AND p.alert_enabled
              AND r.score >= p.alert_min_score
              AND pos.is_active""";

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * 🔔 숫자. 마지막 확인 시각을 같은 문장에서 읽어서 비교한다.
     * 회원이 없으면(탈퇴 등) empty.
     */
    public Optional<Long> countUnread(Long userId) {
        String sql = """
                SELECT (SELECT COUNT(*)
                        FROM recommendations r
                        JOIN user_profiles p ON p.user_id = r.user_id
                        JOIN positions pos ON pos.id = r.position_id
                        WHERE r.user_id = u.id
                          AND %s
                          AND r.created_at > u.last_checked_at) AS unread
                FROM users u
                WHERE u.id = :userId
                """.formatted(IS_ALERT);
        return jdbc.queryForList(sql, new MapSqlParameterSource("userId", userId), Long.class)
                .stream().findFirst();
    }

    /** 마지막으로 모두 읽음을 누른 시각 (가입 시각이 처음 값). 회원이 없으면 empty */
    public Optional<OffsetDateTime> findLastCheckedAt(Long userId) {
        return jdbc.queryForList("SELECT last_checked_at FROM users WHERE id = :userId",
                        new MapSqlParameterSource("userId", userId), OffsetDateTime.class)
                .stream().findFirst();
    }

    /**
     * 알림 목록. 읽은 것도 같이 보여 주고 is_new 로 구분한다 (하나씩 읽음 처리는 없음).
     * is_new 는 넘겨받은 lastCheckedAt 과 비교해서, 응답의 last_checked_at 과 항상 맞게 한다.
     * 최근에 생긴 것부터 limit 개 (같은 시각이면 점수 높은 것부터).
     */
    public List<NotificationResponse> findRecent(Long userId, OffsetDateTime lastCheckedAt, int limit) {
        String sql = """
                SELECT r.score, r.created_at, (r.created_at > :lastCheckedAt) AS is_new,
                       pos.id AS position_id, pos.name AS position_name,
                       jp.id AS job_posting_id, jp.title, jp.deadline, jp.status,
                       c.id AS company_id, c.name AS company_name
                FROM recommendations r
                JOIN user_profiles p ON p.user_id = r.user_id
                JOIN positions pos ON pos.id = r.position_id
                JOIN job_postings jp ON jp.id = pos.job_posting_id
                JOIN companies c ON c.id = jp.company_id
                WHERE r.user_id = :userId
                  AND %s
                ORDER BY r.created_at DESC, r.score DESC, r.position_id DESC
                LIMIT :limit
                """.formatted(IS_ALERT);
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId)
                .addValue("lastCheckedAt", lastCheckedAt.withOffsetSameInstant(ZoneOffset.UTC))
                .addValue("limit", limit);
        return jdbc.query(sql, params, (rs, rowNum) -> toNotification(rs));
    }

    /**
     * 모두 읽음: last_checked_at = 지금. 바꾼 줄 수를 돌려준다 (0 = 없는 회원).
     * - 지금은 DB 시각(now())을 쓴다. recommendations.created_at 도 DB 가 찍으므로 같은 시계로 비교하려고
     * - GREATEST: 이미 더 늦은 시각이면 그대로 둔다 (뒤로 가서 읽은 알림이 다시 새 알림이 되지 않게)
     */
    public int markAllRead(Long userId) {
        return jdbc.update("""
                UPDATE users SET last_checked_at = GREATEST(last_checked_at, now())
                WHERE id = :userId
                """, new MapSqlParameterSource("userId", userId));
    }

    private static NotificationResponse toNotification(ResultSet rs) throws SQLException {
        Ref company = new Ref(rs.getLong("company_id"), rs.getString("company_name"));
        PostingRef posting = new PostingRef(
                rs.getLong("job_posting_id"),
                rs.getString("title"),
                seoul(rs.getObject("deadline", OffsetDateTime.class)),
                rs.getString("status"),
                company);
        return new NotificationResponse(
                rs.getDouble("score"),   // NUMERIC(5,2) → 86.5
                rs.getBoolean("is_new"),
                new Ref(rs.getLong("position_id"), rs.getString("position_name")),
                posting,
                seoul(rs.getObject("created_at", OffsetDateTime.class)));
    }

    private static OffsetDateTime seoul(OffsetDateTime time) {
        return time == null ? null : time.atZoneSameInstant(SEOUL).toOffsetDateTime();
    }
}
