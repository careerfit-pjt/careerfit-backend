package com.careerfit.posting.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import com.careerfit.posting.dto.CloseType;
import com.careerfit.posting.dto.JobPostingSearchCondition;
import com.careerfit.posting.dto.JobPostingSummaryResponse;
import com.careerfit.posting.dto.JobPostingSummaryResponse.CompanyRef;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 공고 목록 조회 전용 (2-10). 읽기만 하므로 엔티티 없이 SQL 로 바로 조회한다.
 * - 배열 겹침(&&) 같은 PostgreSQL 문법을 쓰고, 조건이 그때그때 붙기 때문에 JPA 대신 SQL
 * - 공고 엔티티(JobPosting)는 2-02 공고 저장에서 만든다
 */
@Repository
@RequiredArgsConstructor
public class JobPostingQueryRepository {

    private static final ZoneId RESPONSE_ZONE = ZoneId.of("Asia/Seoul");

    private final NamedParameterJdbcTemplate jdbc;

    /** 조건에 맞는 공고 한 페이지. userId 가 null 이면(비로그인) is_scrapped 는 모두 false */
    public List<JobPostingSummaryResponse> findPage(JobPostingSearchCondition condition, Long userId) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String scrapped = "FALSE";
        if (userId != null) {
            scrapped = "EXISTS (SELECT 1 FROM scraps s WHERE s.job_posting_id = jp.id AND s.user_id = :userId)";
            params.addValue("userId", userId);
        }
        params.addValue("limit", condition.size());
        params.addValue("offset", condition.offset());

        String sql = """
                SELECT jp.id, jp.title, c.id AS company_id, c.name AS company_name,
                       jp.region, jp.career, jp.deadline, jp.close_type, jp.status,
                       %s AS is_scrapped
                FROM job_postings jp
                JOIN companies c ON c.id = jp.company_id
                %s
                %s
                LIMIT :limit OFFSET :offset
                """.formatted(scrapped, where(condition, params), orderBy(condition));

        return jdbc.query(sql, params, (rs, rowNum) -> toSummary(rs));
    }

    /** 조건에 맞는 전체 개수 (page.total) */
    public long count(JobPostingSearchCondition condition) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = """
                SELECT COUNT(*)
                FROM job_postings jp
                JOIN companies c ON c.id = jp.company_id
                %s
                """.formatted(where(condition, params));
        Long total = jdbc.queryForObject(sql, params, Long.class);
        return total == null ? 0 : total;
    }

    /**
     * WHERE 절. 조건이 있는 것만 AND 로 붙인다.
     * 값은 모두 :이름 파라미터로 넘겨서 SQL 에 사용자 입력이 직접 붙지 않게 한다.
     */
    private String where(JobPostingSearchCondition condition, MapSqlParameterSource params) {
        List<String> clauses = new ArrayList<>();

        switch (condition.status()) {
            case OPEN -> clauses.add("jp.status = 'open'");
            case CLOSED -> clauses.add("jp.status = 'closed'");
            case ALL -> { }
        }

        // 배열 겹침: 공고의 코드 중 하나라도 고른 값과 같으면 통과 (가입 폼 칸과 같은 이름)
        addOverlap(clauses, params, "jp.location_codes", "regions", condition.regions());
        addOverlap(clauses, params, "jp.job_codes", "roles", condition.roles());
        addOverlap(clauses, params, "jp.job_type_codes", "jobTypes", condition.jobTypes());

        // 경력: 글자('경력 3~5년')가 제각각이라 숫자 칸으로 판단
        switch (condition.career()) {
            case NEW -> clauses.add("jp.min_years = 0");                               // 신입 지원 가능 (빈칸은 신입으로 안 봄)
            case EXP -> clauses.add("(jp.max_years IS NULL OR jp.max_years > 0)");   // 신입만 뽑는 공고(0~0) 제외, 연차 빈칸은 경력으로 남김
            case ANY -> { }
        }

        // 검색어: 제목 · 기업 이름 · 키워드 중 하나에 들어 있으면 (대소문자 무시)
        if (condition.q() != null) {
            clauses.add("""
                    (jp.title ILIKE :q ESCAPE '\\'
                     OR c.name ILIKE :q ESCAPE '\\'
                     OR jp.keywords ILIKE :q ESCAPE '\\')""");
            params.addValue("q", "%" + escapeLike(condition.q()) + "%");
        }

        return clauses.isEmpty() ? "" : "WHERE " + String.join("\n  AND ", clauses);
    }

    /** column && ARRAY[...]::varchar[]. 리스트가 비면 붙이지 않음 (= 거르지 않음) */
    private void addOverlap(List<String> clauses, MapSqlParameterSource params,
                            String column, String name, List<String> values) {
        if (values.isEmpty()) {
            return;
        }
        clauses.add(column + " && ARRAY[:" + name + "]::varchar[]"); // 리스트는 ?, ?, ? 로 펼쳐진다
        params.addValue(name, values);
    }

    /** 검색어 속 %, _ 를 글자 그대로 찾게 한다 ("100%" 가 모든 공고와 맞지 않게) */
    private static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * 정렬. 값이 빈 공고(게시일 없음, 상시채용이라 마감일 없음)는 맨 뒤.
     * 같은 값끼리는 id 큰 것(나중에 저장된 것)이 먼저 → 페이지를 넘겨도 순서가 흔들리지 않음
     */
    private String orderBy(JobPostingSearchCondition condition) {
        return switch (condition.sort()) {
            case LATEST -> "ORDER BY jp.posted_at DESC NULLS LAST, jp.id DESC";
            case DEADLINE -> "ORDER BY jp.deadline ASC NULLS LAST, jp.id DESC";
        };
    }

    private JobPostingSummaryResponse toSummary(ResultSet rs) throws SQLException {
        OffsetDateTime deadline = rs.getObject("deadline", OffsetDateTime.class);
        return new JobPostingSummaryResponse(
                rs.getLong("id"),
                rs.getString("title"),
                new CompanyRef(rs.getLong("company_id"), rs.getString("company_name")),
                rs.getString("region"),
                rs.getString("career"),
                deadline == null ? null : deadline.atZoneSameInstant(RESPONSE_ZONE).toOffsetDateTime(),
                CloseType.toCode(rs.getString("close_type")),   // '마감일' → '1' (명세 코드)
                rs.getString("status"),
                rs.getBoolean("is_scrapped")
        );
    }
}
