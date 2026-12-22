package com.careerfit.posting.repository;

import com.careerfit.posting.dto.CompanySearchCondition;
import com.careerfit.posting.dto.CompanySummaryResponse;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 기업 목록 · 검색 (3-06 기업 탐색). 읽기만 하므로 SQL 로 바로 조회한다 */
@Repository
@RequiredArgsConstructor
public class CompanyQueryRepository {

    /**
     * 이름 정렬 기준. 수집한 기업의 60% 이상이 "(주)"로 시작해서, 그대로 정렬하면 "(주)가~하" 다음에 "가~하"가 또 나온다.
     * 앞의 (주) · ㈜ · 주식회사를 떼고 글자 번호순(COLLATE "C")으로 정렬한다: DB 기본(en_US.utf8)은 한글을 가나다순으로 안 놓음
     */
    private static final String SORT_NAME =
            "regexp_replace(c.name, '^\\s*(\\(주\\)|㈜|주식회사)\\s*', '') COLLATE \"C\"";

    /** 채용 중인 공고 수 */
    private static final String OPEN_COUNT =
            "(SELECT COUNT(*) FROM job_postings jp WHERE jp.company_id = c.id AND jp.status = 'open')";

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * 조건에 맞는 기업 한 페이지. 채용 중인 공고가 많은 순, 같으면 이름순, 그다음 번호순
     * (페이지를 넘겨도 순서가 흔들리지 않게). 이름순은 SORT_NAME
     */
    public List<CompanySummaryResponse> findPage(CompanySearchCondition condition) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit", condition.size())
                .addValue("offset", condition.offset());
        String sql = """
                SELECT c.id, c.name, NULLIF(BTRIM(c.industry), '') AS industry, %s AS open_count
                FROM companies c
                %s
                ORDER BY open_count DESC, %s ASC, c.id ASC
                LIMIT :limit OFFSET :offset
                """.formatted(OPEN_COUNT, where(condition, params), SORT_NAME);
        return jdbc.query(sql, params, (rs, rowNum) -> new CompanySummaryResponse(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("industry"),
                rs.getLong("open_count")));
    }

    /** 조건에 맞는 전체 개수 (page.total) */
    public long count(CompanySearchCondition condition) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM companies c " + where(condition, params),
                params, Long.class);
        return total == null ? 0 : total;
    }

    private String where(CompanySearchCondition condition, MapSqlParameterSource params) {
        List<String> clauses = new ArrayList<>();
        if (!condition.includeClosed()) {
            clauses.add("EXISTS (SELECT 1 FROM job_postings jp WHERE jp.company_id = c.id AND jp.status = 'open')");
        }
        if (condition.q() != null) {
            clauses.add("c.name ILIKE :q ESCAPE '\\'");
            params.addValue("q", "%" + escapeLike(condition.q()) + "%");
        }
        return clauses.isEmpty() ? "" : "WHERE " + String.join(" AND ", clauses);
    }

    /** 검색어 속 %, _ 를 글자 그대로 찾게 한다 */
    private static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
