package com.careerfit.coverletter.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.careerfit.coverletter.dto.CoverLetterFeedbackResponse;
import com.careerfit.coverletter.dto.CoverLetterFeedbackResponse.PositionRef;
import com.careerfit.global.aiclient.AiFeedbackClient;
import com.careerfit.global.aiclient.dto.FeedbackRequest;
import com.careerfit.global.aiclient.dto.FeedbackRequest.CoverLetterText;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 자소서 첨삭 (6-05). 진짜 DB + 가짜 AI 서버 응답.
 * AI 호출이 트랜잭션 밖이라 @Transactional 없이 돌리고, 만든 회원 · 공고 · 기업은 끝나면 지운다.
 */
@SpringBootTest
class CoverLetterFeedbackServiceTest {

    private static final String CONTENT = "저는 백엔드 개발자로서 결제 API 를 만들었습니다.";

    @Autowired
    CoverLetterFeedbackService service;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    AiFeedbackClient ai;

    String tag;
    Long me;
    Long companyId;
    Long postingId;
    Long letterId;

    @BeforeEach
    void setUp() {
        tag = "FB-TEST-" + System.nanoTime();
        me = user();
        companyId = insert("INSERT INTO companies (saramin_company_id, name) VALUES (?, '가나소프트') RETURNING id", tag);
        postingId = posting(tag + "-1");
        letterId = letter(me, postingId);
    }

    @AfterEach
    void tearDown() {
        // 자소서 · 이력서 · 가입 폼은 회원을 지우면 같이 지워지고 (CASCADE), 부문 · 요건은 공고를 지우면 같이 지워진다
        jdbc.update("DELETE FROM users WHERE email LIKE ?", tag + "%");
        jdbc.update("DELETE FROM job_postings WHERE company_id = ?", companyId);
        jdbc.update("DELETE FROM companies WHERE id = ?", companyId);
    }

    @Test
    void 첨삭하면_글과_기준_부문을_저장하고_고친_시각은_그대로() {
        Long position = position(postingId, "백엔드 개발자");
        Long required = requirement(position, "required", "Java 경력 3년 이상");
        Long resumeId = primaryResume("2026 하반기 백엔드");
        Long career = resumeItem(resumeId, "career", "가나소프트 백엔드 개발 2년");
        Timestamp updatedAt = (Timestamp) row().get("updated_at");
        given(ai.feedback(any())).willReturn("좋은 점\n경력이 잘 드러나요.");

        CoverLetterFeedbackResponse response = service.feedback(me, letterId);

        assertThat(response.feedback()).isEqualTo("좋은 점\n경력이 잘 드러나요.");
        assertThat(response.position()).isEqualTo(new PositionRef(position, "백엔드 개발자"));
        assertThat(response.resumeId()).isEqualTo(resumeId);
        assertThat(response.feedbackAt().getOffset().getId()).isEqualTo("+09:00");
        verify(ai).feedback(new FeedbackRequest("백엔드 개발자",
                List.of(new Line(required, "required", "Java 경력 3년 이상")),
                List.of(new Line(career, "career", "가나소프트 백엔드 개발 2년")),
                new CoverLetterText("지원 동기", CONTENT)));

        Map<String, Object> row = row();
        assertThat(row).containsEntry("feedback", "좋은 점\n경력이 잘 드러나요.")
                .containsEntry("position_id", position)
                .containsEntry("updated_at", updatedAt);
        assertThat(((Timestamp) row.get("feedback_at")).toInstant()).isEqualTo(response.feedbackAt().toInstant());
    }

    @Test
    void 다시_첨삭하면_덮어쓴다() {
        position(postingId, "백엔드 개발자");
        given(ai.feedback(any())).willReturn("첫 번째", "두 번째");

        service.feedback(me, letterId);
        service.feedback(me, letterId);

        assertThat(row()).containsEntry("feedback", "두 번째");
    }

    @Test
    void 부문이_여러_개면_숨기지_않은_요건이_가장_많은_부문() {
        Long few = position(postingId, "프론트엔드");
        requirement(few, "required", "React");
        Long many = position(postingId, "백엔드");
        requirement(many, "required", "Java");
        requirement(many, "preferred", "AWS");
        Long hiddenReqs = position(postingId, "데이터");
        requirement(hiddenReqs, "required", "SQL");
        jdbc.update("UPDATE requirements SET is_active = FALSE WHERE id = ?", requirement(hiddenReqs, "duty", "숨김1"));
        jdbc.update("UPDATE requirements SET is_active = FALSE WHERE id = ?", requirement(hiddenReqs, "duty", "숨김2"));
        Long hidden = position(postingId, "숨긴 부문");
        for (int i = 0; i < 5; i++) {
            requirement(hidden, "duty", "업무 " + i);
        }
        jdbc.update("UPDATE positions SET is_active = FALSE WHERE id = ?", hidden);
        given(ai.feedback(any())).willReturn("첨삭");

        assertThat(service.feedback(me, letterId).position().id()).isEqualTo(many);
        assertThat(row()).containsEntry("position_id", many);
    }

    @Test
    void 요건_수가_같으면_번호가_작은_부문() {
        Long first = position(postingId, "A 부문");
        requirement(first, "required", "Java");
        Long second = position(postingId, "B 부문");
        requirement(second, "required", "Kotlin");
        given(ai.feedback(any())).willReturn("첨삭");

        assertThat(service.feedback(me, letterId).position().id()).isEqualTo(first);
    }

    @Test
    void 대표_이력서가_없으면_가입_폼_태그로_대신한다() {
        position(postingId, "백엔드 개발자");
        resumeItem(resume("대표 아닌 이력서"), "skill", "Python");
        profile(3, "학사", "{Java,\"Spring Boot\"}", "{정보처리기사}");
        given(ai.feedback(any())).willReturn("첨삭");

        assertThat(service.feedback(me, letterId).resumeId()).isNull();

        assertThat(sentResumeItems()).containsExactly(
                new Line(null, "career", "경력 3년"),
                new Line(null, "education", "학사"),
                new Line(null, "skill", "Java"),
                new Line(null, "skill", "Spring Boot"),
                new Line(null, "certificate", "정보처리기사"));
    }

    @Test
    void 대표_이력서에_정리된_줄이_없어도_가입_폼_태그로_대신한다() {
        position(postingId, "백엔드 개발자");
        primaryResume("빈 이력서");
        profile(0, null, "{Java}", "{}");
        given(ai.feedback(any())).willReturn("첨삭");

        assertThat(service.feedback(me, letterId).resumeId()).isNull();
        assertThat(sentResumeItems()).containsExactly(new Line(null, "skill", "Java"));
    }

    @Test
    void 가입_폼도_없으면_빈_목록으로_첨삭한다() {
        position(postingId, "백엔드 개발자");
        given(ai.feedback(any())).willReturn("첨삭");

        service.feedback(me, letterId);

        assertThat(sentResumeItems()).isEmpty();
    }

    @Test
    void 공통_자소서는_422이고_AI를_부르지_않는다() {
        Long common = letter(me, null);

        assertError(() -> service.feedback(me, common), ErrorCode.NOT_LINKED_TO_POSTING);
        verifyNoInteractions(ai);
    }

    @Test
    void 공고에_숨기지_않은_부문이_없으면_422() {
        jdbc.update("UPDATE positions SET is_active = FALSE WHERE id = ?", position(postingId, "숨긴 부문"));

        assertError(() -> service.feedback(me, letterId), ErrorCode.NO_POSITIONS);
        verifyNoInteractions(ai);
    }

    @Test
    void 남의_자소서는_403_없는_자소서는_404_없는_회원은_401() {
        Long other = user();

        assertError(() -> service.feedback(other, letterId), ErrorCode.FORBIDDEN);
        assertError(() -> service.feedback(me, Long.MAX_VALUE), ErrorCode.NOT_FOUND);
        assertError(() -> service.feedback(Long.MAX_VALUE, letterId), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(ai);
    }

    @Test
    void AI가_실패하면_502이고_아무것도_저장하지_않는다() {
        position(postingId, "백엔드 개발자");
        given(ai.feedback(any())).willThrow(new BusinessException(ErrorCode.AI_FAILED));

        assertError(() -> service.feedback(me, letterId), ErrorCode.AI_FAILED);
        assertThat(row()).containsEntry("feedback", null).containsEntry("feedback_at", null)
                .containsEntry("position_id", null);
    }

    @Test
    void 첨삭하는_동안_본문을_고치면_409이고_옛_본문의_첨삭은_저장하지_않는다() {
        position(postingId, "백엔드 개발자");
        given(ai.feedback(any())).willAnswer(invocation -> {
            jdbc.update("UPDATE cover_letters SET content = '새 본문', updated_at = now() WHERE id = ?", letterId);
            return "옛 본문의 첨삭";
        });

        assertError(() -> service.feedback(me, letterId), ErrorCode.COVER_LETTER_CHANGED);
        assertThat(row()).containsEntry("feedback", null).containsEntry("content", "새 본문");
    }

    @Test
    void 첨삭하는_동안_자소서를_지우면_404() {
        position(postingId, "백엔드 개발자");
        given(ai.feedback(any())).willAnswer(invocation -> {
            jdbc.update("DELETE FROM cover_letters WHERE id = ?", letterId);
            return "첨삭";
        });

        assertError(() -> service.feedback(me, letterId), ErrorCode.NOT_FOUND);
    }

    // 보조 함수

    private List<Line> sentResumeItems() {
        ArgumentCaptor<FeedbackRequest> sent = ArgumentCaptor.forClass(FeedbackRequest.class);
        verify(ai).feedback(sent.capture());
        return sent.getValue().resumeItems();
    }

    private static void assertError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(code));
    }

    private Map<String, Object> row() {
        return jdbc.queryForMap("SELECT content, feedback, feedback_at, position_id, updated_at FROM cover_letters WHERE id = ?",
                letterId);
    }

    private Long user() {
        return insert("INSERT INTO users (email, name, password_hash) VALUES (?, '테스트', 'x') RETURNING id",
                tag + "-" + System.nanoTime() + "@test.local");
    }

    private Long posting(String externalId) {
        return insert("INSERT INTO job_postings (company_id, external_id, url, title) "
                + "VALUES (?, ?, 'https://example.test', '백엔드 채용') RETURNING id", companyId, externalId);
    }

    private Long letter(Long userId, Long jobPostingId) {
        return insert("INSERT INTO cover_letters (user_id, job_posting_id, title, content, updated_at) "
                + "VALUES (?, ?, '지원 동기', ?, ?) RETURNING id",
                userId, jobPostingId, CONTENT, Timestamp.from(Instant.parse("2026-12-20T01:00:00Z")));
    }

    private Long position(Long jobPostingId, String name) {
        return insert("INSERT INTO positions (job_posting_id, name) VALUES (?, ?) RETURNING id", jobPostingId, name);
    }

    private Long requirement(Long positionId, String type, String content) {
        return insert("INSERT INTO requirements (position_id, type, content) VALUES (?, ?, ?) RETURNING id",
                positionId, type, content);
    }

    private Long resume(String title) {
        return insert("INSERT INTO resumes (user_id, title) VALUES (?, ?) RETURNING id", me, title);
    }

    private Long primaryResume(String title) {
        Long id = resume(title);
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", id, me);
        return id;
    }

    private Long resumeItem(Long resumeId, String type, String content) {
        return insert("INSERT INTO resume_items (resume_id, type, content) VALUES (?, ?, ?) RETURNING id",
                resumeId, type, content);
    }

    private void profile(int careerYears, String educationLevel, String skills, String certificates) {
        jdbc.update("INSERT INTO user_profiles (user_id, career_years, education_level, skills, certificates) "
                + "VALUES (?, ?, ?, ?::varchar[], ?::varchar[])", me, careerYears, educationLevel, skills, certificates);
    }

    private Long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
