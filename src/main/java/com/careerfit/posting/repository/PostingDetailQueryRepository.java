package com.careerfit.posting.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.careerfit.posting.dto.CloseType;
import com.careerfit.posting.dto.CompanyDetailResponse;
import com.careerfit.posting.dto.CompanyDetailResponse.CompanyPosting;
import com.careerfit.posting.dto.JobPostingDetailResponse;
import com.careerfit.posting.dto.JobPostingDetailResponse.Item;
import com.careerfit.posting.dto.JobPostingDetailResponse.My;
import com.careerfit.posting.dto.JobPostingDetailResponse.PositionDetail;
import com.careerfit.posting.dto.JobPostingDetailResponse.Requirements;
import com.careerfit.posting.dto.JobPostingSummaryResponse.CompanyRef;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 공고 상세 · 기업 페이지 조회 전용 (3-06). 목록(2-10)처럼 읽기만 해서 SQL 로 바로 조회한다 */
@Repository
@RequiredArgsConstructor
public class PostingDetailQueryRepository {

    private static final ZoneId RESPONSE_ZONE = ZoneId.of("Asia/Seoul");

    private final NamedParameterJdbcTemplate jdbc;

    /** 마감 공고도 나온다. userId 가 null 이면(비로그인) my 는 null */
    public Optional<JobPostingDetailResponse> findPosting(Long id, Long userId) {
        List<PositionDetail> positions = findPositions(id);
        My my = userId == null ? null : findMy(id, userId);

        String sql = """
                SELECT jp.id, jp.title, c.id AS company_id, c.name AS company_name, jp.url,
                       jp.region, jp.career, jp.deadline, jp.close_type, jp.status
                FROM job_postings jp
                JOIN companies c ON c.id = jp.company_id
                WHERE jp.id = :id
                """;
        return jdbc.query(sql, Map.of("id", id), (rs, rowNum) -> new JobPostingDetailResponse(
                rs.getLong("id"),
                rs.getString("title"),
                new CompanyRef(rs.getLong("company_id"), rs.getString("company_name")),
                rs.getString("url"),
                rs.getString("region"),
                rs.getString("career"),
                deadline(rs),
                CloseType.toCode(rs.getString("close_type")),
                rs.getString("status"),
                positions,
                my
        )).stream().findFirst();
    }

    public Optional<CompanyDetailResponse> findCompany(Long id) {
        String postingSql = """
                SELECT id, title, deadline, close_type, status
                FROM job_postings
                WHERE company_id = :id
                ORDER BY (status = 'open') DESC, posted_at DESC NULLS LAST, id DESC
                """;
        List<CompanyPosting> postings = jdbc.query(postingSql, Map.of("id", id), (rs, rowNum) -> new CompanyPosting(
                rs.getLong("id"), rs.getString("title"), deadline(rs),
                CloseType.toCode(rs.getString("close_type")), rs.getString("status")));

        return jdbc.query("SELECT id, name, industry FROM companies WHERE id = :id", Map.of("id", id),
                (rs, rowNum) -> new CompanyDetailResponse(
                        rs.getLong("id"), rs.getString("name"), rs.getString("industry"), postings)
        ).stream().findFirst();
    }

    /** 부문과 요건을 한 번에 읽는다. 요건이 하나도 없는 부문도 나오게 LEFT JOIN, 숨긴 요건은 ON 에서 거른다 */
    private List<PositionDetail> findPositions(Long postingId) {
        String sql = """
                SELECT p.id, p.name, p.location, r.id AS requirement_id, r.type, r.content
                FROM positions p
                LEFT JOIN requirements r ON r.position_id = p.id AND r.is_active
                WHERE p.job_posting_id = :id AND p.is_active
                ORDER BY p.id, r.id
                """;
        Map<Long, PositionDetail> positions = new LinkedHashMap<>();
        jdbc.query(sql, Map.of("id", postingId), rs -> {
            Long positionId = rs.getLong("id");
            PositionDetail position = positions.get(positionId);
            if (position == null) {
                position = new PositionDetail(positionId, rs.getString("name"), rs.getString("location"),
                        new Requirements(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
                positions.put(positionId, position);
            }
            String type = rs.getString("type");
            if (type != null) {
                itemsOf(position.requirements(), type)
                        .add(new Item(rs.getLong("requirement_id"), rs.getString("content")));
            }
        });
        return List.copyOf(positions.values());
    }

    private static List<Item> itemsOf(Requirements requirements, String type) {
        return switch (type) {
            case "required" -> requirements.required();
            case "preferred" -> requirements.preferred();
            case "duty" -> requirements.duty();
            default -> throw new IllegalStateException("모르는 요건 종류: " + type);
        };
    }

    private My findMy(Long postingId, Long userId) {
        String sql = """
                SELECT EXISTS (SELECT 1 FROM scraps
                               WHERE job_posting_id = :id AND user_id = :userId) AS scrapped,
                       (SELECT id FROM applications
                        WHERE job_posting_id = :id AND user_id = :userId) AS application_id,
                       (SELECT id FROM cover_letters
                        WHERE job_posting_id = :id AND user_id = :userId) AS cover_letter_id
                """;
        MapSqlParameterSource params = new MapSqlParameterSource("id", postingId).addValue("userId", userId);
        return jdbc.queryForObject(sql, params, (rs, rowNum) -> new My(
                rs.getBoolean("scrapped"),
                rs.getObject("application_id", Long.class),
                rs.getObject("cover_letter_id", Long.class)));
    }

    private static OffsetDateTime deadline(ResultSet rs) throws SQLException {
        OffsetDateTime deadline = rs.getObject("deadline", OffsetDateTime.class);
        return deadline == null ? null : deadline.atZoneSameInstant(RESPONSE_ZONE).toOffsetDateTime();
    }
}
