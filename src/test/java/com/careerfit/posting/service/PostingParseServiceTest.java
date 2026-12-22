package com.careerfit.posting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import java.util.List;
import java.util.Map;

import com.careerfit.global.aiclient.AiPostingClient;
import com.careerfit.global.aiclient.dto.RequirementSplitResult;
import com.careerfit.global.aiclient.dto.RequirementSplitResult.PositionResult;
import com.careerfit.global.aiclient.dto.RequirementSplitResult.RequirementResult;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.posting.dto.ParseMode;
import com.careerfit.recommend.dto.NewPositionsEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진짜 DB 에 저장되는 모양 확인 (3-03). AI 서버는 가짜(MockitoBean), 본문은 가짜 회사 · 가짜 문장.
 * 테스트가 끝나면 롤백되어 DB 에 안 남는다.
 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class PostingParseServiceTest {

    static final String BODY = "가짜 본문 v1";

    @Autowired
    PostingParseService parseService;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationEvents events;

    @MockitoBean
    AiPostingClient aiClient;

    Long postingId;

    @BeforeEach
    void setUp() {
        Long companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-3-03-C', '가짜회사')
                RETURNING id
                """, Long.class);
        postingId = insertPosting(companyId, "TEST-3-03-1", "백엔드 개발자 채용", BODY);
    }

    @Test
    void 처음_정리하면_부문_요건이_저장되고_rule_ok() {
        aiReturns(BODY, ok(position("백엔드", "서울 강남구", req("required", "Java 3년"), req("preferred", "AWS 경험"))));

        String status = parseService.reparse(postingId);

        assertThat(status).isEqualTo("rule_ok");
        assertThat(parseStatus()).isEqualTo("rule_ok");
        assertThat(activePositions()).containsExactly("백엔드");
        assertThat(activeRequirements("백엔드")).containsExactly("required:Java 3년", "preferred:AWS 경험");
    }

    @Test
    void 두_번_정리해도_부문_요건_번호가_그대로() {
        aiReturns(BODY, ok(
                position("백엔드", null, req("required", "Java 3년"), req("duty", "API 개발")),
                position("프론트엔드", null, req("required", "React 2년"))));

        parseService.reparse(postingId);
        List<Map<String, Object>> first = allRows();
        parseService.reparse(postingId);
        List<Map<String, Object>> second = allRows();

        assertThat(second).isEqualTo(first);
        assertThat(first).hasSize(3);
    }

    @Test
    void 사라진_요건은_숨기고_바뀐_문장은_새_줄로() {
        aiReturns(BODY, ok(position("백엔드", null, req("required", "Java 3년"), req("preferred", "AWS 경험"))));
        parseService.reparse(postingId);
        Long javaId = requirementId("Java 3년");
        Long awsId = requirementId("AWS 경험");

        aiReturns(BODY, ok(position("백엔드", null, req("required", "Java 5년"), req("preferred", "AWS 경험"))));
        parseService.reparse(postingId);

        assertThat(isActive("requirements", javaId)).isFalse();
        assertThat(requirementId("AWS 경험")).isEqualTo(awsId);
        assertThat(isActive("requirements", awsId)).isTrue();
        assertThat(activeRequirements("백엔드")).containsExactlyInAnyOrder("required:Java 5년", "preferred:AWS 경험");
    }

    @Test
    void 사라진_부문은_요건까지_숨기고_다시_나오면_같은_번호로_살아난다() {
        aiReturns(BODY, ok(
                position("백엔드", null, req("required", "Java 3년")),
                position("데이터", null, req("required", "SQL"))));
        parseService.reparse(postingId);
        Long dataId = positionId("데이터");
        Long sqlId = requirementId("SQL");

        aiReturns(BODY, ok(position("백엔드", null, req("required", "Java 3년"))));
        parseService.reparse(postingId);
        assertThat(isActive("positions", dataId)).isFalse();
        assertThat(isActive("requirements", sqlId)).isFalse();

        aiReturns(BODY, ok(
                position("백엔드", null, req("required", "Java 3년")),
                position("데이터", null, req("required", "SQL"))));
        parseService.reparse(postingId);
        assertThat(positionId("데이터")).isEqualTo(dataId);
        assertThat(isActive("positions", dataId)).isTrue();
        assertThat(isActive("requirements", sqlId)).isTrue();
    }

    @Test
    void 근무지가_없으면_공고_region을_쓴다() {
        aiReturns(BODY, ok(position("백엔드", null, req("required", "Java 3년"))));

        parseService.reparse(postingId);

        assertThat(jdbc.queryForObject("SELECT location FROM positions WHERE job_posting_id = ?",
                String.class, postingId)).isEqualTo("서울 전체");
    }

    @Test
    void 같은_이름_부문이_두_번_오면_요건을_합친다() {
        aiReturns(BODY, ok(
                position("백엔드", null, req("required", "Java 3년")),
                position("백엔드", null, req("preferred", "AWS 경험"))));

        parseService.reparse(postingId);

        assertThat(activePositions()).containsExactly("백엔드");
        assertThat(activeRequirements("백엔드")).containsExactly("required:Java 3년", "preferred:AWS 경험");
    }

    @Test
    void 정리_실패면_failed와_제목_부문만_남고_예전_요건은_숨긴다() {
        aiReturns(BODY, ok(position("백엔드", null, req("required", "Java 3년"))));
        parseService.reparse(postingId);

        aiReturns(BODY, new RequirementSplitResult("failed", "no_sections",
                List.of(position("백엔드 개발자 채용", null))));
        String status = parseService.reparse(postingId);

        assertThat(status).isEqualTo("failed");
        assertThat(parseStatus()).isEqualTo("failed");
        assertThat(activePositions()).containsExactly("백엔드 개발자 채용");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM requirements r JOIN positions p ON p.id = r.position_id
                WHERE p.job_posting_id = ? AND r.is_active
                """, Integer.class, postingId)).isZero();
    }

    @Test
    void 정리하는_사이_본문이_바뀌면_저장하지_않고_pending_그대로() {
        given(aiClient.splitRequirements(anyString(), eq(BODY))).willAnswer(invocation -> {
            jdbc.update("UPDATE job_postings SET raw_content = '가짜 본문 v2' WHERE id = ?", postingId);
            return ok(position("백엔드", null, req("required", "Java 3년")));
        });

        String status = parseService.reparse(postingId);

        assertThat(status).isNull();
        assertThat(parseStatus()).isEqualTo("pending");
        assertThat(activePositions()).isEmpty();
    }

    @Test
    void pending_공고만_정리하고_AI가_실패한_공고는_pending으로_남긴다() {
        Long companyId = jdbc.queryForObject(
                "SELECT company_id FROM job_postings WHERE id = ?", Long.class, postingId);
        Long brokenId = insertPosting(companyId, "TEST-3-03-2", "AI 실패 공고", "가짜 본문 실패");
        Long doneId = insertPosting(companyId, "TEST-3-03-3", "이미 정리된 공고", "가짜 본문 완료");
        jdbc.update("UPDATE job_postings SET parse_status = 'llm_fixed' WHERE id = ?", doneId);

        given(aiClient.splitRequirements(any(), any()))
                .willAnswer(invocation -> ok(position(invocation.getArgument(0), null, req("duty", "가짜 업무"))));
        given(aiClient.splitRequirements(any(), eq("가짜 본문 실패")))
                .willThrow(new BusinessException(ErrorCode.AI_FAILED));

        parseService.parse(ParseMode.PENDING);

        assertThat(parseStatus()).isEqualTo("rule_ok");
        assertThat(parseStatusOf(brokenId)).isEqualTo("pending");
        assertThat(parseStatusOf(doneId)).isEqualTo("llm_fixed");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM positions WHERE job_posting_id = ?",
                Integer.class, doneId)).isZero();
    }

    @Test
    void ALL은_정리된_공고도_다시_하지만_LLM이_고친_공고는_건너뛴다() {
        Long companyId = jdbc.queryForObject(
                "SELECT company_id FROM job_postings WHERE id = ?", Long.class, postingId);
        Long doneId = insertPosting(companyId, "TEST-3-03-3", "이미 정리된 공고", "가짜 본문 완료");
        jdbc.update("UPDATE job_postings SET parse_status = 'rule_ok' WHERE id = ?", postingId);
        jdbc.update("UPDATE job_postings SET parse_status = 'llm_fixed' WHERE id = ?", doneId);
        given(aiClient.splitRequirements(any(), any()))
                .willAnswer(invocation -> ok(position(invocation.getArgument(0), null, req("duty", "가짜 업무"))));

        parseService.parse(ParseMode.ALL);

        assertThat(activePositions()).containsExactly("백엔드 개발자 채용");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM positions WHERE job_posting_id = ?",
                Integer.class, doneId)).isZero();
    }

    @Test
    void 처음_생긴_부문만_새_부문으로_알린다() {
        aiReturns(BODY, ok(position("백엔드", null, req("required", "Java 3년")), position("데이터", null)));
        parseService.reparse(postingId);
        assertThat(newPositionIds()).containsExactly(positionId("백엔드"), positionId("데이터"));

        // 본문이 바뀌어 데이터가 사라지고 프론트엔드가 생김
        changeBody("가짜 본문 v2");
        aiReturns("가짜 본문 v2", ok(position("백엔드", null), position("프론트엔드", null)));
        parseService.parse(ParseMode.PENDING);
        assertThat(newPositionIds()).containsExactly(positionId("프론트엔드"));

        // 숨겼던 데이터가 다시 나와도 새 부문이 아니다
        changeBody(BODY);
        parseService.reparse(postingId);
        assertThat(newPositionIds()).isEmpty();
    }

    @Test
    void 정리_규칙만_바꿔서_다시_돌리면_부문_이름이_달라져도_새_부문이_아니다() {
        aiReturns(BODY, ok(position("백엔드", null)));
        parseService.reparse(postingId);
        newPositionIds();

        aiReturns(BODY, ok(position("백엔드 개발", null)));
        parseService.reparse(postingId);

        assertThat(activePositions()).containsExactly("백엔드 개발");
        assertThat(newPositionIds()).isEmpty();
    }

    @Test
    void 없는_공고는_JOB_POSTING_NOT_FOUND() {
        assertThatThrownBy(() -> parseService.reparse(-1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.JOB_POSTING_NOT_FOUND);
    }

    // ───────── 도우미 ─────────

    /** 지난번에 부른 뒤로 새 부문이라고 알린 번호 */
    private List<Long> newPositionIds() {
        List<Long> ids = events.stream(NewPositionsEvent.class).flatMap(e -> e.positionIds().stream()).toList();
        events.clear();
        return ids;
    }

    private void changeBody(String body) {
        jdbc.update("UPDATE job_postings SET raw_content = ?, parse_status = 'pending' WHERE id = ?", body, postingId);
    }

    private Long insertPosting(Long companyId, String externalId, String title, String body) {
        return jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title, region, raw_content)
                VALUES (?, ?, 'https://example.com/test', ?, '서울 전체', ?)
                RETURNING id
                """, Long.class, companyId, externalId, title, body);
    }

    private void aiReturns(String body, RequirementSplitResult result) {
        given(aiClient.splitRequirements(anyString(), eq(body))).willReturn(result);
    }

    private static RequirementSplitResult ok(PositionResult... positions) {
        return new RequirementSplitResult("rule_ok", null, List.of(positions));
    }

    private static PositionResult position(String name, String location, RequirementResult... requirements) {
        return new PositionResult(name, location, List.of(), List.of(requirements));
    }

    private static RequirementResult req(String type, String content) {
        return new RequirementResult(type, content);
    }

    private String parseStatus() {
        return parseStatusOf(postingId);
    }

    private String parseStatusOf(Long id) {
        return jdbc.queryForObject("SELECT parse_status FROM job_postings WHERE id = ?", String.class, id);
    }

    private List<String> activePositions() {
        return jdbc.queryForList("SELECT name FROM positions WHERE job_posting_id = ? AND is_active ORDER BY id",
                String.class, postingId);
    }

    private List<String> activeRequirements(String positionName) {
        return jdbc.queryForList("""
                SELECT r.type || ':' || r.content FROM requirements r JOIN positions p ON p.id = r.position_id
                WHERE p.job_posting_id = ? AND p.name = ? AND r.is_active ORDER BY r.id
                """, String.class, postingId, positionName);
    }

    private List<Map<String, Object>> allRows() {
        return jdbc.queryForList("""
                SELECT p.id AS position_id, p.is_active AS position_active, r.id AS requirement_id, r.is_active
                FROM positions p LEFT JOIN requirements r ON r.position_id = p.id
                WHERE p.job_posting_id = ? ORDER BY p.id, r.id
                """, postingId);
    }

    private Long positionId(String name) {
        return jdbc.queryForObject("SELECT id FROM positions WHERE job_posting_id = ? AND name = ?",
                Long.class, postingId, name);
    }

    private Long requirementId(String content) {
        return jdbc.queryForObject("""
                SELECT r.id FROM requirements r JOIN positions p ON p.id = r.position_id
                WHERE p.job_posting_id = ? AND r.content = ?
                """, Long.class, postingId, content);
    }

    private boolean isActive(String table, Long id) {
        return jdbc.queryForObject("SELECT is_active FROM " + table + " WHERE id = ?", Boolean.class, id);
    }
}
