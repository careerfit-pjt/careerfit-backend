package com.careerfit.resume.repository;

import java.util.List;

import com.careerfit.resume.dto.ResumeItemInput;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

/**
 * resume_items 에 줄을 한 번에 넣는다 (3-05 이력서 수정).
 * resume_items 엔티티는 3-04(효은님, 줄 나누기)에서 만들므로, 겹치지 않게 여기서는 SQL 로만 넣는다.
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
