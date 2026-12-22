package com.careerfit.recommend.repository;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

import com.careerfit.recommend.dto.PositionScore;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 추천 줄(recommendations) 저장 (5-05) */
@Repository
@RequiredArgsConstructor
public class RecommendationSaveRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * 새 공고 추천 저장. 새로 저장했거나 알림으로 바꾼 줄 수를 돌려준다.
     * 채점하는 사이 대표 이력서가 바뀌었으면 옛 점수라서 저장하지 않고 empty (다시 채점해야 함)
     * - 이미 new_posting 이면 그대로 둔다. 배치를 다시 돌려도 알림이 두 번 울리지 않는다
     * - recalculated 면, 새 부문이 생긴 뒤 이 배치보다 회원 다시 계산(5-01)이 먼저 돈 것이다. 점수 · 이력서는 5-01 이
     *   쓴 값을 두고, 회원에게는 처음 보는 공고이므로 new_posting 으로 바꿔 알림이 가게 한다
     * - created_at 은 clock_timestamp(). 기본값(now)은 트랜잭션이 시작된 시각이라 "모두 읽음"보다 앞설 수 있다 (5-06)
     */
    @Transactional
    public OptionalInt saveNewPosting(long userId, Long resumeId, List<PositionScore> scores) {
        if (!lockIfCurrent(userId, resumeId)) {
            return OptionalInt.empty();
        }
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
        return OptionalInt.of(saved);
    }

    /**
     * 회원 다시 계산 저장 (5-01). 채점하는 사이 대표 이력서가 바뀌었으면 옛 점수라서 아무것도 안 하고 false
     * - 이미 있는 줄은 score · resume_id 를 새로 쓰고 reason 은 그대로. created_at 은 recalculated 줄만 새로 쓰고
     *   new_posting 줄은 그대로 둔다 (바꾸면 읽은 알림이 다시 울림, 5-06)
     * - 새 줄은 recalculated. 새 공고 배치(5-05)가 나중에 new_posting 으로 바꿀 수 있다
     * - 지우는 줄은 계산을 시작하기 전에 있던 줄(before) 중 이번에 추천하지 않은 것. 계산하는 사이 배치가 넣은 줄과
     *   좌표가 덜 채워져 이번에 채점하지 못한 부문(keep)의 줄은 지우지 않는다
     *
     * @param scores 추천 최저 점수 이상인 것만
     */
    @Transactional
    public boolean saveRecalculated(long userId, Long resumeId, List<PositionScore> scores,
                                    Collection<Long> keep, Collection<Long> before) {
        if (!lockIfCurrent(userId, resumeId)) {
            return false;
        }
        SqlParameterSource[] rows = scores.stream().map(s -> new MapSqlParameterSource("userId", userId)
                .addValue("positionId", s.positionId())
                .addValue("resumeId", resumeId)
                .addValue("score", s.score())).toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate("""
                INSERT INTO recommendations (user_id, position_id, resume_id, score, reason, created_at)
                VALUES (:userId, :positionId, CAST(:resumeId AS BIGINT), :score, 'recalculated', clock_timestamp())
                ON CONFLICT (user_id, position_id)
                DO UPDATE SET score = EXCLUDED.score, resume_id = EXCLUDED.resume_id,
                              created_at = CASE WHEN recommendations.reason = 'new_posting'
                                                THEN recommendations.created_at ELSE EXCLUDED.created_at END
                """, rows);

        Set<Long> removable = new HashSet<>(before);
        scores.forEach(s -> removable.remove(s.positionId()));
        removable.removeAll(keep);
        if (!removable.isEmpty()) {
            jdbc.update("DELETE FROM recommendations WHERE user_id = :userId AND position_id IN (:positionIds)",
                    new MapSqlParameterSource("userId", userId).addValue("positionIds", removable));
        }
        return true;
    }

    /**
     * 회원 줄을 잠그고, resumeId 가 지금 계산해도 쓸 이력서인지 확인한다 (ScoringResult.resumeId 와 같은 규칙:
     * 대표 이력서에 정리된 줄이 없으면 null = 가입 폼). 잠근 동안은 대표 이력서를 바꾸지 못한다. 없는 회원이면 false
     */
    @Transactional
    public boolean lockIfCurrent(long userId, Long resumeId) {
        return !jdbc.queryForList("""
                SELECT u.id FROM users u
                WHERE u.id = :userId
                  AND CAST(:resumeId AS BIGINT) IS NOT DISTINCT FROM (
                      SELECT r.id FROM resumes r
                      WHERE r.id = u.primary_resume_id
                        AND EXISTS (SELECT 1 FROM resume_items i WHERE i.resume_id = r.id))
                FOR UPDATE
                """, new MapSqlParameterSource("userId", userId).addValue("resumeId", resumeId), Long.class).isEmpty();
    }
}
