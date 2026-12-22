package com.careerfit.recommend.repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

import com.careerfit.global.code.CodeTable;
import com.careerfit.global.code.CodeType;
import com.careerfit.recommend.dto.EmbeddingTarget.Line;
import com.careerfit.recommend.dto.EmbeddingTarget.Position;
import com.careerfit.recommend.dto.EmbeddingTarget.Profile;
import com.careerfit.recommend.service.EmbeddingText;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 좌표가 빈 줄 찾기 · 좌표 저장 (4-02). vector 칸은 JPA 로 다루지 않아서 SQL 로 쓴다.
 * - find: 번호가 afterId 보다 큰 빈 줄을 번호 순으로 limit 개. 실패한 줄이 있어도 그다음 줄로 넘어갈 수 있다
 * - save: 저장했으면 true. 계산하는 사이 줄이 지워졌거나 원래 글자가 바뀌었으면 false (빈칸 그대로 두고 다음에 다시)
 */
@Repository
@RequiredArgsConstructor
public class EmbeddingRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final CodeTable codeTable;

    // ───────── 부문 · 요건 (숨긴 줄은 추천에 안 쓰므로 뺀다. 다시 보이게 되면 그때 채워진다) ─────────

    public List<Position> findPositions(long afterId, int limit) {
        return find("""
                SELECT p.id, p.job_posting_id, p.name, j.title, j.keywords
                FROM positions p JOIN job_postings j ON j.id = p.job_posting_id
                WHERE p.embedding IS NULL AND p.is_active AND p.id > :afterId
                ORDER BY p.id LIMIT :limit
                """, afterId, limit, (rs, rowNum) -> new Position(
                rs.getLong("id"),
                EmbeddingText.position(rs.getString("title"), rs.getString("name"), rs.getString("keywords")),
                rs.getLong("job_posting_id"), rs.getString("title"), rs.getString("keywords")));
    }

    /** 공고 줄을 먼저 잠그고(FOR SHARE) 제목 · 키워드가 그대로일 때만 저장한다 */
    public boolean savePosition(Position target, float[] embedding) {
        return save("""
                UPDATE positions p SET embedding = CAST(:embedding AS vector)
                FROM (SELECT id FROM job_postings
                      WHERE id = :postingId AND title = :title
                        AND keywords IS NOT DISTINCT FROM CAST(:keywords AS TEXT)
                      FOR SHARE) j
                WHERE p.id = :id AND p.job_posting_id = j.id
                """, target.id(), embedding, new MapSqlParameterSource("postingId", target.postingId())
                .addValue("title", target.title())
                .addValue("keywords", target.keywords()));
    }

    /** 공고 제목 · 키워드가 바뀌면 부문 좌표를 비워 다시 채우게 한다 */
    public void clearPositions(long postingId) {
        jdbc.update("UPDATE positions SET embedding = NULL WHERE job_posting_id = :postingId",
                new MapSqlParameterSource("postingId", postingId));
    }

    public List<Line> findRequirements(long afterId, int limit) {
        return find("""
                SELECT id, content FROM requirements
                WHERE embedding IS NULL AND is_active AND id > :afterId
                ORDER BY id LIMIT :limit
                """, afterId, limit, (rs, rowNum) ->
                new Line(rs.getLong("id"), EmbeddingText.limit(rs.getString("content"))));
    }

    public boolean saveRequirement(Line target, float[] embedding) {
        return save("UPDATE requirements SET embedding = CAST(:embedding AS vector) WHERE id = :id",
                target.id(), embedding, new MapSqlParameterSource());
    }

    // ───────── 이력서 · 이력서 줄 (수정하면 새 이력서로 저장되므로(3-05) 글자가 바뀌지 않는다) ─────────

    /** 줄이 아직 없는 이력서(PDF 만 올린 상태)는 좌표로 만들 내용이 없어서 뺀다. 줄이 저장되면(3-04) 채워진다 */
    public List<Line> findResumes(long afterId, int limit) {
        return find("""
                SELECT r.id, array_agg(i.content ORDER BY i.id) AS contents
                FROM resumes r JOIN resume_items i ON i.resume_id = r.id
                WHERE r.embedding IS NULL AND r.id > :afterId
                GROUP BY r.id
                ORDER BY r.id LIMIT :limit
                """, afterId, limit, (rs, rowNum) ->
                new Line(rs.getLong("id"), EmbeddingText.resume(strings(rs, "contents"))));
    }

    public boolean saveResume(Line target, float[] embedding) {
        return save("UPDATE resumes SET embedding = CAST(:embedding AS vector) WHERE id = :id",
                target.id(), embedding, new MapSqlParameterSource());
    }

    public List<Line> findResumeItems(long afterId, int limit) {
        return find("""
                SELECT id, content FROM resume_items
                WHERE embedding IS NULL AND id > :afterId
                ORDER BY id LIMIT :limit
                """, afterId, limit, (rs, rowNum) ->
                new Line(rs.getLong("id"), EmbeddingText.resumeLine(rs.getString("content"))));
    }

    public boolean saveResumeItem(Line target, float[] embedding) {
        return save("UPDATE resume_items SET embedding = CAST(:embedding AS vector) WHERE id = :id",
                target.id(), embedding, new MapSqlParameterSource());
    }

    // ───────── 가입 폼 ─────────

    public List<Profile> findProfiles(long afterId, int limit) {
        return find("""
                SELECT user_id, desired_roles, desired_industries, skills, certificates, updated_at
                FROM user_profiles
                WHERE profile_embedding IS NULL AND user_id > :afterId
                ORDER BY user_id LIMIT :limit
                """, afterId, limit, (rs, rowNum) -> new Profile(
                rs.getLong("user_id"),
                EmbeddingText.profile(
                        codeTable.names(CodeType.JOB, strings(rs, "desired_roles")),
                        strings(rs, "skills"),
                        strings(rs, "certificates"),
                        codeTable.names(CodeType.INDUSTRY, strings(rs, "desired_industries"))),
                rs.getObject("updated_at", OffsetDateTime.class)));
    }

    /** 계산하는 사이 폼을 다시 저장했으면 예전 내용의 좌표라서 버린다 */
    public boolean saveProfile(Profile target, float[] embedding) {
        return save("""
                UPDATE user_profiles SET profile_embedding = CAST(:embedding AS vector)
                WHERE user_id = :id AND updated_at = :updatedAt
                """, target.id(), embedding, new MapSqlParameterSource("updatedAt", target.updatedAt()));
    }

    /** 폼을 다시 저장하면 좌표를 비워 다시 채우게 한다 */
    public void clearProfile(long userId) {
        jdbc.update("UPDATE user_profiles SET profile_embedding = NULL WHERE user_id = :userId",
                new MapSqlParameterSource("userId", userId));
    }

    // ───────── 공통 ─────────

    private <T> List<T> find(String sql, long afterId, int limit, RowMapper<T> mapper) {
        return jdbc.query(sql, new MapSqlParameterSource("afterId", afterId).addValue("limit", limit), mapper);
    }

    private boolean save(String sql, long id, float[] embedding, MapSqlParameterSource params) {
        return jdbc.update(sql, params.addValue("id", id).addValue("embedding", toVector(embedding))) == 1;
    }

    /** pgvector 글자 표기: [0.1,0.2,...] */
    private static String toVector(float[] embedding) {
        StringBuilder sb = new StringBuilder(embedding.length * 13).append('[');
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(embedding[i]);
        }
        return sb.append(']').toString();
    }

    private static List<String> strings(ResultSet rs, String column) throws SQLException {
        Array array = rs.getArray(column);
        return array == null ? List.of() : List.of((String[]) array.getArray());
    }
}
