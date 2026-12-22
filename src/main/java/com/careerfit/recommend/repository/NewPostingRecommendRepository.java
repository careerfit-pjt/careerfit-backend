package com.careerfit.recommend.repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;

import com.careerfit.recommend.dto.PositionScore;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 새 공고 추천 배치의 조회 · 저장 (5-05) */
@Repository
@RequiredArgsConstructor
public class NewPostingRecommendRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** 가입 폼을 끝낸 회원. 폼이 없으면 비교할 조건이 없어서 뺀다 */
    public List<Long> findUserIds() {
        return jdbc.getJdbcOperations().queryForList("SELECT user_id FROM user_profiles ORDER BY user_id", Long.class);
    }

    /** 번호가 fromId 이상인 부문 (숨긴 부문 제외) */
    public List<Long> findPositionIdsFrom(long fromId) {
        return jdbc.queryForList("SELECT id FROM positions WHERE id >= :fromId AND is_active ORDER BY id",
                new MapSqlParameterSource("fromId", fromId), Long.class);
    }

    /**
     * 지금 추천해도 되는 부문만 남긴다. 마감 처리(2-03)는 한 시간마다 돌아서, 가져올 때 이미 마감일이 지난 공고도
     * 잠깐 open 이다. 그대로 두면 끝난 공고가 알림으로 간다
     */
    public List<Long> findRecommendable(Collection<Long> positionIds, Instant now) {
        return jdbc.queryForList("""
                SELECT p.id FROM positions p JOIN job_postings j ON j.id = p.job_posting_id
                WHERE p.id = ANY(:positionIds) AND p.is_active
                  AND j.status = 'open' AND (j.deadline IS NULL OR j.deadline >= :now)
                ORDER BY p.id
                """, new MapSqlParameterSource("positionIds", positionIds.toArray(Long[]::new))
                .addValue("now", now.atOffset(ZoneOffset.UTC)), Long.class);
    }

    /**
     * 추천 줄 저장. 새로 저장했거나 알림으로 바꾼 줄 수를 돌려준다.
     * - 이미 new_posting 이면 그대로 둔다. 배치를 다시 돌려도 알림이 두 번 울리지 않는다
     * - recalculated 면, 새 부문이 생긴 뒤 이 배치보다 회원 다시 계산(5-01)이 먼저 돈 것이다. 점수 · 이력서는 5-01 이
     *   쓴 값을 두고, 회원에게는 처음 보는 공고이므로 new_posting 으로 바꿔 알림이 가게 한다
     * - created_at 은 clock_timestamp(). 기본값(now)은 트랜잭션이 시작된 시각이라 "모두 읽음"보다 앞설 수 있다 (5-06)
     */
    @Transactional
    public int save(long userId, Long resumeId, List<PositionScore> scores) {
        SqlParameterSource[] rows = scores.stream().map(s -> new MapSqlParameterSource("userId", userId)
                .addValue("positionId", s.positionId())
                .addValue("resumeId", resumeId)
                .addValue("score", s.score())).toArray(SqlParameterSource[]::new);
        int saved = 0;
        for (int count : jdbc.batchUpdate("""
                INSERT INTO recommendations (user_id, position_id, resume_id, score, reason, created_at)
                VALUES (:userId, :positionId, CAST(:resumeId AS BIGINT), :score, 'new_posting', clock_timestamp())
                ON CONFLICT (user_id, position_id)
                DO UPDATE SET reason = EXCLUDED.reason, created_at = EXCLUDED.created_at
                WHERE recommendations.reason = 'recalculated'
                """, rows)) {
            saved += count;
        }
        return saved;
    }
}
