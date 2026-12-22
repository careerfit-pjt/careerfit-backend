package com.careerfit.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Map;

import com.careerfit.analysis.dto.AnalysisDetailResponse;
import com.careerfit.analysis.dto.AnalysisDetailResponse.Item;
import com.careerfit.analysis.dto.AnalysisDetailResponse.RequirementRef;
import com.careerfit.analysis.dto.AnalysisDetailResponse.ResumeItemRef;
import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.global.aiclient.AiAnalysisClient;
import com.careerfit.global.aiclient.dto.InterviewQuestionRequest;
import com.careerfit.global.aiclient.dto.InterviewQuestionRequest.JudgedRequirement;
import com.careerfit.global.aiclient.dto.VerdictRequest;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 자세히 분석 저장 (6-02)과 조회 (6-03). 진짜 DB + 가짜 AI 서버 응답.
 * 테스트용 회원 · 이력서 · 공고는 모두 가짜 값이고, 끝나면 지운다.
 */
@SpringBootTest
class AnalysisServiceTest {

    static final List<String> QUESTIONS = List.of("첫 질문?", "\"둘째\", 질문?");

    @Autowired
    AnalysisService analysisService;

    @Autowired
    AnalysisSaveService saveService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    AiAnalysisClient ai;

    Long me;
    Long resumeId;
    Long careerLine;
    Long skillLine;
    Long positionId;
    Long duty;
    Long required;
    Long preferred;

    @BeforeEach
    void setUp() {
        given(ai.interviewQuestions(any())).willReturn(QUESTIONS);
        me = insert("INSERT INTO users (email, name, password_hash) VALUES (?, '테스트', 'x') RETURNING id",
                "analysis-" + System.nanoTime() + "@test.local");
        resumeId = createResume("2026 하반기 백엔드");
        careerLine = createResumeItem(resumeId, "career", "가나소프트 백엔드 개발 2년");
        skillLine = createResumeItem(resumeId, "skill", "Java, Spring Boot");
        setPrimary(resumeId);

        Long companyId = insert("INSERT INTO companies (saramin_company_id, name) VALUES (?, '가나소프트') RETURNING id",
                "ANL-TEST-" + System.nanoTime());
        Long postingId = insert("INSERT INTO job_postings (company_id, external_id, url, title) "
                + "VALUES (?, ?, 'https://example.test', '백엔드 채용') RETURNING id",
                companyId, "ANL-TEST-" + System.nanoTime());
        positionId = insert("INSERT INTO positions (job_posting_id, name) VALUES (?, '백엔드 개발자') RETURNING id",
                postingId);
        duty = createRequirement("duty", "사내 API 개발");
        required = createRequirement("required", "Java 경력 3년 이상");
        preferred = createRequirement("preferred", "꼼꼼한 분");
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM users WHERE id = ?", me);   // 이력서 · 분석까지 cascade
        jdbc.update("DELETE FROM job_postings WHERE external_id LIKE 'ANL-TEST-%'");
        jdbc.update("DELETE FROM companies WHERE saramin_company_id LIKE 'ANL-TEST-%'");
    }

    @Test
    void 분석하면_analyses_1줄과_요건마다_판정_1줄이_생긴다() {
        given(ai.judge(any())).willReturn(goodVerdicts());

        AnalysisSummaryResponse summary = analysisService.create(me, positionId);

        assertThat(summary.score()).isEqualTo(70.0);   // (업무 2 + 필수 1.5) / 5, 우대는 이력서로 알 수 없어서 뺌
        assertThat(summary.position().name()).isEqualTo("백엔드 개발자");
        assertThat(summary.resume().id()).isEqualTo(resumeId);
        assertThat(summary.resume().title()).isEqualTo("2026 하반기 백엔드");
        assertThat(summary.itemsCount()).isEqualTo(3);
        assertThat(summary.createdAt().getOffset().getId()).isEqualTo("+09:00");

        assertThat(jdbc.queryForMap("SELECT user_id, position_id, resume_id, interview_questions::text AS q "
                + "FROM analyses WHERE id = ?", summary.id()))
                .containsEntry("user_id", me).containsEntry("position_id", positionId)
                .containsEntry("resume_id", resumeId).containsEntry("q", "[\"첫 질문?\", \"\\\"둘째\\\", 질문?\"]");
        assertThat(itemsOf(summary.id()))
                .extracting(m -> m.get("requirement_id"), m -> m.get("verdict"), m -> m.get("resume_item_id"),
                        m -> m.get("reason"), m -> m.get("checkable"))
                .containsExactly(
                        tuple(duty, "met", careerLine, "백엔드 개발 경력이 있음", true),
                        tuple(required, "partial", careerLine, "경력이 1년 모자람", true),
                        tuple(preferred, "unmet", null, "꼼꼼함은 이력서로 확인할 수 없음", false));
    }

    @Test
    void 숨기지_않은_요건과_대표_이력서의_줄만_보낸다() {
        Long hidden = createRequirement("required", "예전 요건");
        jdbc.update("UPDATE requirements SET is_active = FALSE WHERE id = ?", hidden);
        createResumeItem(createResume("대표 아닌 이력서"), "skill", "Python");
        given(ai.judge(any())).willReturn(goodVerdicts());

        analysisService.create(me, positionId);

        verify(ai).judge(new VerdictRequest("백엔드 개발자",
                List.of(new Line(duty, "duty", "사내 API 개발"),
                        new Line(required, "required", "Java 경력 3년 이상"),
                        new Line(preferred, "preferred", "꼼꼼한 분")),
                List.of(new Line(careerLine, "career", "가나소프트 백엔드 개발 2년"),
                        new Line(skillLine, "skill", "Java, Spring Boot"))));
    }

    @Test
    void 다시_분석하면_새_줄이고_예전_결과는_그대로() {
        given(ai.judge(any())).willReturn(goodVerdicts());
        Long first = analysisService.create(me, positionId).id();

        Long second = analysisService.create(me, positionId).id();

        assertThat(second).isNotEqualTo(first);
        assertThat(itemsOf(first)).hasSize(3);
        assertThat(itemsOf(second)).hasSize(3);
    }

    @Test
    void AI가_실패하면_아무것도_안_남고_다시_누르면_한_번만_저장된다() {
        given(ai.judge(any())).willThrow(new BusinessException(ErrorCode.AI_FAILED)).willReturn(goodVerdicts());

        assertFails(ErrorCode.AI_FAILED);
        assertThat(analysisCount()).isZero();

        analysisService.create(me, positionId);
        assertThat(analysisCount()).isEqualTo(1);
    }

    @Test
    void 같은_요건_판정이_두_번_오면_UNIQUE에_걸려_분석도_안_남는다() {
        // AiAnalysisClient 가 먼저 막지만, 뚫려도 DB 가 막고 analyses 줄까지 같이 취소되는지 확인
        List<Verdict> twice = List.of(new Verdict(duty, "met", careerLine, "첫 번째", true),
                new Verdict(duty, "unmet", null, "두 번째", true));

        assertThatThrownBy(() -> saveService.save(me, positionId, resumeId,
                List.of(new Line(duty, "duty", "사내 API 개발")), twice, QUESTIONS))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(analysisCount()).isZero();
    }

    @Test
    void 없거나_숨긴_부문이면_POSITION_NOT_FOUND() {
        jdbc.update("UPDATE positions SET is_active = FALSE WHERE id = ?", positionId);
        assertFails(ErrorCode.POSITION_NOT_FOUND);

        positionId = -1L;
        assertFails(ErrorCode.POSITION_NOT_FOUND);
        verifyNoInteractions(ai);
    }

    @Test
    void 대표_이력서가_없으면_NO_PRIMARY_RESUME() {
        setPrimary(null);

        assertFails(ErrorCode.NO_PRIMARY_RESUME);
        verifyNoInteractions(ai);
    }

    @Test
    void 요건이_없는_부문이면_NO_REQUIREMENTS() {
        jdbc.update("UPDATE requirements SET is_active = FALSE WHERE position_id = ?", positionId);

        assertFails(ErrorCode.NO_REQUIREMENTS);
        verifyNoInteractions(ai);
    }

    @Test
    void 대표_이력서에_줄이_없으면_NO_RESUME_ITEMS() {
        jdbc.update("DELETE FROM resume_items WHERE resume_id = ?", resumeId);

        assertFails(ErrorCode.NO_RESUME_ITEMS);
        verifyNoInteractions(ai);
    }

    @Test
    void 없는_회원이면_UNAUTHORIZED() {
        assertThatThrownBy(() -> analysisService.create(-1L, positionId))
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(ai);
    }

    @Test
    void 판정을_기다리는_사이_이력서를_지우면_NO_PRIMARY_RESUME() {
        given(ai.judge(any())).willAnswer(call -> {
            jdbc.update("DELETE FROM resumes WHERE id = ?", resumeId);
            return goodVerdicts();
        });

        assertFails(ErrorCode.NO_PRIMARY_RESUME);
        assertThat(analysisCount()).isZero();
    }

    // ── 면접 질문 (6-03) ──

    @Test
    void 면접_질문은_판정이_붙은_요건으로_만든다() {
        given(ai.judge(any())).willReturn(goodVerdicts());

        analysisService.create(me, positionId);

        verify(ai).interviewQuestions(new InterviewQuestionRequest("백엔드 개발자",
                List.of(new JudgedRequirement("duty", "사내 API 개발", "met", "백엔드 개발 경력이 있음"),
                        new JudgedRequirement("required", "Java 경력 3년 이상", "partial", "경력이 1년 모자람"),
                        new JudgedRequirement("preferred", "꼼꼼한 분", "unmet", "꼼꼼함은 이력서로 확인할 수 없음")),
                List.of(new Line(careerLine, "career", "가나소프트 백엔드 개발 2년"),
                        new Line(skillLine, "skill", "Java, Spring Boot"))));
    }

    @Test
    void 면접_질문만_실패하면_판정과_점수는_저장하고_질문은_빈_목록() {
        given(ai.judge(any())).willReturn(goodVerdicts());
        given(ai.interviewQuestions(any())).willThrow(new BusinessException(ErrorCode.AI_FAILED));

        Long id = analysisService.create(me, positionId).id();

        AnalysisDetailResponse detail = analysisService.get(me, id);
        assertThat(detail.score()).isEqualTo(70.0);
        assertThat(detail.items()).hasSize(3);
        assertThat(detail.interviewQuestions()).isEmpty();
    }

    // ── 조회 (6-03) ──

    @Test
    void 결과를_조회하면_요약과_판정과_면접_질문이_나온다() {
        given(ai.judge(any())).willReturn(goodVerdicts());
        AnalysisSummaryResponse summary = analysisService.create(me, positionId);

        AnalysisDetailResponse detail = analysisService.get(me, summary.id());

        assertThat(detail).usingRecursiveComparison().ignoringFields("items", "interviewQuestions")
                .isEqualTo(AnalysisDetailResponse.of(summary, List.of(), List.of()));
        assertThat(detail.interviewQuestions()).isEqualTo(QUESTIONS);
        assertThat(detail.items()).containsExactly(
                new Item("met", true, new RequirementRef(duty, "duty", "사내 API 개발", true),
                        new ResumeItemRef(careerLine, "가나소프트 백엔드 개발 2년"), "백엔드 개발 경력이 있음"),
                new Item("partial", true, new RequirementRef(required, "required", "Java 경력 3년 이상", true),
                        new ResumeItemRef(careerLine, "가나소프트 백엔드 개발 2년"), "경력이 1년 모자람"),
                new Item("unmet", false, new RequirementRef(preferred, "preferred", "꼼꼼한 분", true),
                        null, "꼼꼼함은 이력서로 확인할 수 없음"));
    }

    @Test
    void 나중에_요건을_숨기거나_이력서_줄을_지워도_예전_판정은_나온다() {
        given(ai.judge(any())).willReturn(goodVerdicts());
        Long id = analysisService.create(me, positionId).id();
        jdbc.update("UPDATE requirements SET is_active = FALSE WHERE id = ?", duty);
        jdbc.update("DELETE FROM resume_items WHERE id = ?", careerLine);

        AnalysisDetailResponse detail = analysisService.get(me, id);

        assertThat(detail.score()).isEqualTo(70.0);
        assertThat(detail.items()).hasSize(3);
        assertThat(detail.items().getFirst().requirement().isActive()).isFalse();
        assertThat(detail.items().getFirst().resumeItem()).isNull();
    }

    @Test
    void 남의_분석은_403_없는_분석은_404() {
        given(ai.judge(any())).willReturn(goodVerdicts());
        Long id = analysisService.create(me, positionId).id();

        assertThatThrownBy(() -> analysisService.get(-1L, id))
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() -> analysisService.get(me, -1L))
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void 목록은_내_것만_최근_것부터_부문으로_거를_수_있다() {
        given(ai.judge(any())).willReturn(goodVerdicts());
        Long first = analysisService.create(me, positionId).id();
        Long second = analysisService.create(me, positionId).id();

        assertThat(analysisService.list(me, null)).extracting(AnalysisSummaryResponse::id)
                .containsExactly(second, first);
        assertThat(analysisService.list(me, positionId)).hasSize(2);
        assertThat(analysisService.list(me, -1L)).isEmpty();
        assertThat(analysisService.list(-1L, positionId)).isEmpty();
    }

    private List<Verdict> goodVerdicts() {
        return List.of(
                new Verdict(duty, "met", careerLine, "백엔드 개발 경력이 있음", true),
                new Verdict(required, "partial", careerLine, "경력이 1년 모자람", true),
                new Verdict(preferred, "unmet", null, "꼼꼼함은 이력서로 확인할 수 없음", false));
    }

    private void assertFails(ErrorCode expected) {
        assertThatThrownBy(() -> analysisService.create(me, positionId))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(expected);
    }

    private long analysisCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM analyses WHERE user_id = ?", Long.class, me);
    }

    private List<Map<String, Object>> itemsOf(Long analysisId) {
        return jdbc.queryForList("SELECT * FROM analysis_items WHERE analysis_id = ? ORDER BY id", analysisId);
    }

    private Long createResume(String title) {
        return insert("INSERT INTO resumes (user_id, title) VALUES (?, ?) RETURNING id", me, title);
    }

    private Long createResumeItem(Long resume, String type, String content) {
        return insert("INSERT INTO resume_items (resume_id, type, content) VALUES (?, ?, ?) RETURNING id",
                resume, type, content);
    }

    private Long createRequirement(String type, String content) {
        return insert("INSERT INTO requirements (position_id, type, content) VALUES (?, ?, ?) RETURNING id",
                positionId, type, content);
    }

    private void setPrimary(Long id) {
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", id, me);
    }

    private Long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
