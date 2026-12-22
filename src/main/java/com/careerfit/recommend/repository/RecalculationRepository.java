package com.careerfit.recommend.repository;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 회원 다시 계산(5-01)이 읽는 것 */
@Repository
@RequiredArgsConstructor
public class RecalculationRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** 회원의 추천 줄 부문 번호. 계산을 시작하기 전에 읽어 두고, 이 중에서만 지운다 */
    public Set<Long> findPositionIds(long userId) {
        return new TreeSet<>(jdbc.queryForList("SELECT position_id FROM recommendations WHERE user_id = :userId",
                new MapSqlParameterSource("userId", userId), Long.class));
    }

    /**
     * 서버가 켜질 때 다시 계산할 회원 (다시 계산 목록은 메모리에만 있어서, 꺼지기 전에 못 한 회원을 찾는다).
     * 가입 폼을 끝낸 회원 중
     * - 추천 줄이 하나도 없음 (맞는 공고가 정말 없는 회원도 들어가지만, 계산이 가벼워서 그냥 다시 한다)
     * - 가입 폼을 고친 시각이 마지막 추천 계산보다 늦음
     * - 추천 줄의 이력서가 지금 계산하면 쓸 이력서와 다름 (대표 이력서를 바꿈. 바꾼 시각은 저장하지 않아서 이렇게 찾는다)
     */
    public List<Long> findStaleUserIds() {
        return jdbc.queryForList("""
                SELECT u.id FROM users u
                JOIN user_profiles f ON f.user_id = u.id
                WHERE NOT EXISTS (SELECT 1 FROM recommendations rc WHERE rc.user_id = u.id)
                   OR f.updated_at > (SELECT MAX(rc.created_at) FROM recommendations rc WHERE rc.user_id = u.id)
                   OR EXISTS (
                       SELECT 1 FROM recommendations rc
                       WHERE rc.user_id = u.id
                         AND rc.resume_id IS DISTINCT FROM (
                             SELECT r.id FROM resumes r
                             WHERE r.id = u.primary_resume_id
                               AND EXISTS (SELECT 1 FROM resume_items i WHERE i.resume_id = r.id)))
                ORDER BY u.id
                """, new MapSqlParameterSource(), Long.class);
    }
}
