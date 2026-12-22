package com.careerfit.resume.repository;

import java.util.List;

import com.careerfit.resume.dto.ResumeItemInput;
import com.careerfit.resume.dto.ResumeItemResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

/**
 * resume_items 에 줄을 한 번에 넣고 (3-05 이력서 수정, 3-04 업로드 후 줄 나누기), 이력서의 줄을 읽는다 (3-04 상세).
 * 줄은 이력서 없이 따로 다루지 않으므로 엔티티 없이 SQL 로만 쓴다.
 * embedding 은 비워 두면 커밋된 뒤 뒤에서 채운다 (4-02).
 */
@Repository
@RequiredArgsConstructor
public class ResumeItemJdbcRepository {

    private static final String INSERT = """
            INSERT INTO resume_items (resume_id, type, content)
            VALUES (:resumeId, :type, :content)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    private static final String SELECT = """
            SELECT id, type, content FROM resume_items
            WHERE resume_id = :resumeId
            ORDER BY id
            """;

    /** 넣은 순서(번호 순) = 이력서에 적힌 순서 */
    public List<ResumeItemResponse> findAllByResume(Long resumeId) {
        return jdbc.query(SELECT, new MapSqlParameterSource("resumeId", resumeId),
                (rs, rowNum) -> new ResumeItemResponse(rs.getLong("id"), rs.getString("type"), rs.getString("content")));
    }

    /** 보낸 순서대로 넣는다 (번호가 순서대로 붙어서 상세 화면도 같은 순서) */
    public void insertAll(Long resumeId, List<ResumeItemInput> items) {
        SqlParameterSource[] batch = items.stream()
                .map(item -> new MapSqlParameterSource("resumeId", resumeId)
                        .addValue("type", item.type())
                        .addValue("content", item.content().strip()))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate(INSERT, batch);
    }
}
