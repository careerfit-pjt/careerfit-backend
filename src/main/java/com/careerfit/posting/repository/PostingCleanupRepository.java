package com.careerfit.posting.repository;

import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 오래된 마감 공고 지우기 (S-04).
 * 회원 데이터가 걸린 공고는 DB 의 RESTRICT · CASCADE 에 맡기지 않고 SQL 에서 먼저 뺀다.
 * - 지원 현황 · 분석: DB 가 막지만(RESTRICT) 에러 대신 미리 거른다
 * - 스크랩: DB 는 같이 지워 버린다(CASCADE)
 * - 자소서: DB 는 공고 연결을 끊는다(SET NULL)
 * 부문 · 요건 · 추천은 공고와 함께 지워지고(CASCADE), 기업은 남긴다.
 */
@Repository
@RequiredArgsConstructor
public class PostingCleanupRepository {

    /** 마감 + 마감일이 기준보다 오래됨 + 회원 데이터가 안 걸림. p 는 job_postings */
    private static final String REMOVABLE = """
            p.status = 'closed' AND p.deadline < :cutoff
            AND NOT EXISTS (SELECT 1 FROM applications a WHERE a.job_posting_id = p.id)
            AND NOT EXISTS (SELECT 1 FROM scraps s WHERE s.job_posting_id = p.id)
            AND NOT EXISTS (SELECT 1 FROM cover_letters c WHERE c.job_posting_id = p.id)
            AND NOT EXISTS (SELECT 1 FROM cover_letters c JOIN positions ps ON ps.id = c.position_id
                            WHERE ps.job_posting_id = p.id)
            AND NOT EXISTS (SELECT 1 FROM analyses an JOIN positions ps ON ps.id = an.position_id
                            WHERE ps.job_posting_id = p.id)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * 지울 수 있는 공고를 찾아 잠근다 (번호 순, 최대 limit 개). 트랜잭션 안에서 불러야 한다.
     * 다른 요청이 그 공고에 스크랩 · 지원을 넣는 중이면 끝날 때까지 기다린다 (FK 확인이 공고 줄을 잠그므로)
     */
    public List<Long> lockRemovable(Instant cutoff, int limit) {
        return jdbc.queryForList("SELECT p.id FROM job_postings p WHERE " + REMOVABLE
                        + " ORDER BY p.id LIMIT :limit FOR UPDATE OF p SKIP LOCKED",
                params(cutoff).addValue("limit", limit), Long.class);
    }

    /**
     * 잠근 공고를 지운다. 잠그는 사이 새로 걸린 회원 데이터가 보이도록 조건을 새 문장에서 다시 확인한다
     * (잠그려고 기다린 동안 커밋된 스크랩은 앞의 SELECT 에는 안 보인다)
     */
    public int deleteIfStillRemovable(List<Long> ids, Instant cutoff) {
        if (ids.isEmpty()) {
            return 0;
        }
        return jdbc.update("DELETE FROM job_postings p WHERE p.id IN (:ids) AND " + REMOVABLE,
                params(cutoff).addValue("ids", ids));
    }

    private static MapSqlParameterSource params(Instant cutoff) {
        return new MapSqlParameterSource().addValue("cutoff", cutoff.atOffset(ZoneOffset.UTC), Types.TIMESTAMP_WITH_TIMEZONE);
    }
}
