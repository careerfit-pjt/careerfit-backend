package com.careerfit.posting.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.careerfit.posting.dto.ParseMode;
import com.careerfit.posting.dto.ParseTarget;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 공고 다시 정리 결과 저장 (3-03).
 * - 같은 부문 · 같은 요건이면 같은 줄을 고쳐야(번호 유지) 해서 INSERT ... ON CONFLICT 를 쓴다. JPA save 로는 못 해서 SQL
 * - 이번에 안 나온 부문 · 요건은 지우지 않고 is_active = false (예전 분석 · 추천이 번호를 가리키고 있음)
 */
@Repository
@RequiredArgsConstructor
public class PostingParseRepository {

    private static final String SELECT_TARGET =
            "SELECT id, title, raw_content, region, parse_status = 'pending' AS pending FROM job_postings WHERE ";

    private static final RowMapper<ParseTarget> TARGET_MAPPER = (rs, rowNum) -> new ParseTarget(
            rs.getLong("id"), rs.getString("title"), rs.getString("raw_content"), rs.getString("region"),
            rs.getBoolean("pending"));

    private final NamedParameterJdbcTemplate jdbc;

    /** 정리할 공고들 (번호 순) */
    public List<ParseTarget> findTargets(ParseMode mode) {
        String where = switch (mode) {
            case PENDING -> "parse_status = 'pending'";
            case ALL -> "parse_status IN ('pending', 'rule_ok', 'failed')";
        };
        String sql = SELECT_TARGET + where + " ORDER BY id";
        return jdbc.query(sql, TARGET_MAPPER);
    }

    public Optional<ParseTarget> findTarget(Long postingId) {
        String sql = SELECT_TARGET + "id = :id";
        return jdbc.query(sql, new MapSqlParameterSource("id", postingId), TARGET_MAPPER).stream().findFirst();
    }

    /**
     * parse_status 기록. 정리하는 사이 본문이 바뀌었으면(2-02 가 새 본문 저장) 고치지 않고 false.
     * 이 UPDATE 가 공고 줄을 잠가서, 저장이 끝날 때까지 본문 변경이 끼어들지 못한다
     */
    public boolean updateParseStatus(Long postingId, String parsedRawContent, String parseStatus) {
        String sql = """
                UPDATE job_postings SET parse_status = :status
                WHERE id = :id AND raw_content IS NOT DISTINCT FROM CAST(:raw AS TEXT)
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", postingId)
                .addValue("raw", parsedRawContent)
                .addValue("status", parseStatus);
        return jdbc.update(sql, params) == 1;
    }

    /** 이 공고에 지금까지 저장된 부문 번호 (숨긴 부문 포함) */
    public List<Long> findPositionIds(Long postingId) {
        return jdbc.queryForList("SELECT id FROM positions WHERE job_posting_id = :postingId",
                new MapSqlParameterSource("postingId", postingId), Long.class);
    }

    /** 부문 저장. (공고, 이름)이 같으면 같은 줄을 고치고 다시 보이게 → 부문 번호 유지 */
    public Long upsertPosition(Long postingId, String name, String location) {
        String sql = """
                INSERT INTO positions (job_posting_id, name, location)
                VALUES (:postingId, :name, :location)
                ON CONFLICT (job_posting_id, name)
                DO UPDATE SET location = EXCLUDED.location, is_active = TRUE
                RETURNING id
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("postingId", postingId)
                .addValue("name", name)
                .addValue("location", location);
        return jdbc.queryForObject(sql, params, Long.class);
    }

    /** 요건 저장. (부문, 종류, 문장)이 같으면 같은 줄을 다시 보이게 → 요건 번호 유지. 문장이 바뀌면 새 줄 */
    public Long upsertRequirement(Long positionId, String type, String content) {
        String sql = """
                INSERT INTO requirements (position_id, type, content)
                VALUES (:positionId, :type, :content)
                ON CONFLICT (position_id, type, content)
                DO UPDATE SET is_active = TRUE
                RETURNING id
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("positionId", positionId)
                .addValue("type", type)
                .addValue("content", content);
        return jdbc.queryForObject(sql, params, Long.class);
    }

    /** 이번에 안 나온 부문 숨기기 + 숨긴 부문의 요건도 숨기기 */
    public void deactivatePositionsExcept(Long postingId, Collection<Long> keepIds) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("postingId", postingId)
                .addValue("keepIds", keepIds);
        jdbc.update("""
                UPDATE positions SET is_active = FALSE
                WHERE job_posting_id = :postingId AND is_active
                """ + notIn("id", keepIds), params);
        jdbc.update("""
                UPDATE requirements SET is_active = FALSE
                WHERE is_active AND position_id IN (
                    SELECT id FROM positions WHERE job_posting_id = :postingId AND NOT is_active)
                """, params);
    }

    /** 이 부문에서 이번에 안 나온 요건 숨기기 */
    public void deactivateRequirementsExcept(Long positionId, Collection<Long> keepIds) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("positionId", positionId)
                .addValue("keepIds", keepIds);
        jdbc.update("""
                UPDATE requirements SET is_active = FALSE
                WHERE position_id = :positionId AND is_active
                """ + notIn("id", keepIds), params);
    }

    /** NOT IN () 는 SQL 오류라서 남길 게 없으면 조건을 빼고 전부 숨긴다 */
    private static String notIn(String column, Collection<Long> keepIds) {
        return keepIds.isEmpty() ? "" : " AND " + column + " NOT IN (:keepIds)";
    }
}
