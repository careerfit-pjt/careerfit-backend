package com.careerfit.recommend.repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.careerfit.global.code.CodeTable;
import com.careerfit.global.code.CodeType;
import com.careerfit.global.code.EducationLevel;
import com.careerfit.recommend.dto.ScoringTarget;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * 예상 적합도 계산에 쓰는 조회 (4-03). 배열 겹침(&&) · 좌표 거리(<=>)를 써서 SQL 로 바로 읽는다.
 * 유사도 = 1 - 코사인 거리
 */
@Repository
@RequiredArgsConstructor
public class ScoringRepository {

    /** 부문이나 요건의 좌표가 아직 덜 채워진 부문. 요건 일부만으로 채점하면 점수가 틀어지므로 다 채워질 때까지 뺀다 */
    private static final String PENDING = """
            (p.embedding IS NULL OR EXISTS (
                SELECT 1 FROM requirements q
                WHERE q.position_id = p.id AND q.is_active AND q.embedding IS NULL))
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final CodeTable codeTable;

    /** 가입 폼을 끝내지 않은 회원이면 empty */
    public Optional<ScoringTarget> findTarget(long userId) {
        // 대표 이력서에 정리된 줄이 하나도 없으면(PDF 에서 글자를 못 읽음) 비교할 게 없어서 가입 폼으로 계산한다
        String sql = """
                SELECT f.desired_roles, f.desired_regions, f.employment_types, f.career_years, f.education_level,
                       f.skills || f.certificates AS tags,
                       r.id AS resume_id,
                       CASE WHEN r.id IS NULL THEN f.profile_embedding
                            WHEN NOT EXISTS (
                                SELECT 1 FROM resume_items i WHERE i.resume_id = r.id AND i.embedding IS NULL)
                            THEN r.embedding
                       END AS embedding
                FROM users u
                JOIN user_profiles f ON f.user_id = u.id
                LEFT JOIN resumes r ON r.id = u.primary_resume_id
                    AND EXISTS (SELECT 1 FROM resume_items i WHERE i.resume_id = r.id)
                WHERE u.id = :userId
                """;
        return jdbc.query(sql, new MapSqlParameterSource("userId", userId), (rs, rowNum) -> new ScoringTarget(
                rs.getObject("resume_id", Long.class),
                rs.getString("embedding"),
                strings(rs, "desired_roles"),
                strings(rs, "desired_regions"),
                strings(rs, "employment_types"),
                rs.getInt("career_years"),   // 비어 있으면 0 = 신입
                rs.getString("education_level"),
                strings(rs, "tags"))).stream().findFirst();
    }

    /**
     * 조건에 맞는 모든 부문 중 회원과 좌표가 가까운 순서로 limit 개. HNSW 색인(idx_positions_active_embedding_hnsw)을 쓸 수 있다.
     * 색인은 먼저 가까운 것을 뽑고 나중에 조건으로 거르므로, 모자라면 이어서 더 찾게(iterative_scan) 해 둔다.
     * 이 설정(set_config 의 true)은 트랜잭션 안에서만 살아 있어서 @Transactional 이 꼭 필요하다
     */
    @Transactional(readOnly = true)
    public List<Candidate> findNearest(ScoringTarget target, int limit) {
        jdbc.getJdbcOperations().execute("""
                SELECT set_config('hnsw.iterative_scan', 'strict_order', true),
                       set_config('hnsw.ef_search', '%d', true)
                """.formatted(limit));
        MapSqlParameterSource params = new MapSqlParameterSource("limit", limit);
        return findCandidates(target, "", "ORDER BY p.embedding <=> CAST(:embedding AS vector) LIMIT :limit", params);
    }

    /** 정해진 부문들 중 조건에 맞는 것 전부 */
    public List<Candidate> findAmong(ScoringTarget target, Collection<Long> positionIds) {
        return findCandidates(target, "AND p.id = ANY(:positionIds)", "", positionIds(positionIds));
    }

    private List<Candidate> findCandidates(ScoringTarget target, String and, String orderBy,
                                           MapSqlParameterSource params) {
        String sql = """
                SELECT p.id, 1 - (p.embedding <=> CAST(:embedding AS vector)) AS similarity
                FROM positions p JOIN job_postings j ON j.id = p.job_posting_id
                WHERE %s AND NOT %s %s
                %s
                """.formatted(conditions(target, params), PENDING, and, orderBy);
        params.addValue("embedding", target.embedding());
        return jdbc.query(sql, params, (rs, rowNum) -> new Candidate(rs.getLong("id"), rs.getDouble("similarity")));
    }

    /** 조건에는 맞지만 좌표가 덜 채워진 부문. positionIds 가 null 이면 모든 부문에서 찾는다 */
    public List<Long> findPending(ScoringTarget target, Collection<Long> positionIds) {
        MapSqlParameterSource params = positionIds == null ? new MapSqlParameterSource() : positionIds(positionIds);
        String sql = """
                SELECT p.id FROM positions p JOIN job_postings j ON j.id = p.job_posting_id
                WHERE %s AND %s %s
                ORDER BY p.id
                """.formatted(conditions(target, params), PENDING,
                positionIds == null ? "" : "AND p.id = ANY(:positionIds)");
        return jdbc.queryForList(sql, params, Long.class);
    }

    /** 요건마다 가장 비슷한 이력서 줄과의 유사도 */
    public List<RequirementMatch> matchResumeItems(Collection<Long> positionIds, long resumeId) {
        return match("SELECT embedding FROM resume_items WHERE resume_id = :resumeId",
                positionIds(positionIds).addValue("resumeId", resumeId));
    }

    /** 요건마다 가장 비슷한 태그와의 유사도. 태그 좌표는 저장하지 않아서 계산한 값을 받는다 */
    public List<RequirementMatch> matchTags(Collection<Long> positionIds, List<float[]> tagEmbeddings) {
        return match("SELECT CAST(t AS vector) AS embedding FROM unnest(:tags) t",
                positionIds(positionIds).addValue("tags",
                        tagEmbeddings.stream().map(EmbeddingRepository::toVector).toArray(String[]::new)));
    }

    /** 요건 · 줄 조합마다 거리를 구한다. 좌표는 커서 표 밖에 저장되므로 AS MATERIALIZED 로 줄 쪽은 한 번만 읽는다 */
    private List<RequirementMatch> match(String linesSql, MapSqlParameterSource params) {
        String sql = """
                WITH lines AS MATERIALIZED (%s)
                SELECT q.position_id, q.type, 1 - MIN(q.embedding <=> l.embedding) AS similarity
                FROM requirements q CROSS JOIN lines l
                WHERE q.position_id = ANY(:positionIds) AND q.is_active
                GROUP BY q.id
                """.formatted(linesSql);
        return jdbc.query(sql, params, (rs, rowNum) -> new RequirementMatch(
                rs.getLong("position_id"), rs.getString("type"), rs.getDouble("similarity")));
    }

    public boolean hasRequirements(Collection<Long> positionIds) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM requirements WHERE position_id = ANY(:positionIds) AND is_active)
                """, positionIds(positionIds), Boolean.class));
    }

    /**
     * 지원할 수 있고 회원이 원하는 공고인지. 회원이 고르지 않은 조건은 거르지 않고,
     * 공고에 값이 없거나 모르는 값이면 통과시킨다 (맞는 공고를 잘못 빼는 것보다 낫다). 연차만 예외:
     * 연차가 빈 '경력' 공고는 공고 목록의 신입 필터(2-10)와 같이 신입에게는 보여 주지 않는다
     */
    private String conditions(ScoringTarget target, MapSqlParameterSource params) {
        List<String> clauses = new ArrayList<>();
        clauses.add("p.is_active");
        clauses.add("j.status = 'open'");

        if (!target.desiredRoles().isEmpty()) {
            clauses.add("(j.job_codes = '{}' OR j.job_codes && CAST(:roles AS varchar[]))");
            params.addValue("roles", array(target.desiredRoles()));
        }
        if (!target.desiredRegions().isEmpty()) {
            // 공고에는 시·도와 구·군이 같이 들어 있다 [서울, 강남구]. 시·도 하나만 있으면 [서울] = 서울 전체라서 강남구를 원해도 맞는다
            clauses.add("""
                    (j.location_codes = '{}' OR j.location_codes && CAST(:regions AS varchar[])
                     OR (cardinality(j.location_codes) = 1 AND j.location_codes && CAST(:parentRegions AS varchar[])))""");
            params.addValue("regions", array(target.desiredRegions()));
            params.addValue("parentRegions", array(codeTable.parentCodes(CodeType.REGION, target.desiredRegions())));
        }
        if (!target.employmentTypes().isEmpty()) {
            clauses.add("(j.job_type_codes = '{}' OR j.job_type_codes && CAST(:employmentTypes AS varchar[]))");
            params.addValue("employmentTypes", array(target.employmentTypes()));
        }

        clauses.add("(j.min_years <= :careerYears OR (j.min_years IS NULL AND :careerYears > 0))");
        clauses.add("(j.max_years IS NULL OR j.max_years >= :careerYears)");
        params.addValue("careerYears", target.careerYears());

        List<String> unmet = EducationLevel.fromCode(target.educationLevel())
                .map(EducationLevel::unmetConditions).orElse(List.of());
        clauses.add("(j.education_code IS NULL OR TRIM(j.education_code) <> ALL(CAST(:unmetEducation AS varchar[])))");
        params.addValue("unmetEducation", array(unmet));

        return String.join("\n  AND ", clauses);
    }

    private static MapSqlParameterSource positionIds(Collection<Long> positionIds) {
        return new MapSqlParameterSource("positionIds", positionIds.toArray(Long[]::new));
    }

    private static String[] array(List<String> values) {
        return values.toArray(String[]::new);
    }

    private static List<String> strings(ResultSet rs, String column) throws SQLException {
        Array array = rs.getArray(column);
        return array == null ? List.of() : List.of((String[]) array.getArray());
    }

    /** 조건에 맞는 부문과, 회원 좌표와의 유사도 */
    public record Candidate(long positionId, double similarity) {
    }

    /** 요건 한 줄의 가장 높은 유사도 */
    public record RequirementMatch(long positionId, String type, double similarity) {
    }
}
