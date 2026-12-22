package com.careerfit.recommend.repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 새 공고 추천 배치의 조회 (5-05) */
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
}
