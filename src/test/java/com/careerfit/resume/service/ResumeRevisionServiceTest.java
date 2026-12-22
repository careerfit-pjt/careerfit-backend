package com.careerfit.resume.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.resume.dto.ResumeItemInput;
import com.careerfit.resume.dto.ResumeRevisionRequest;
import com.careerfit.resume.dto.ResumeRevisionResponse;
import com.careerfit.resume.dto.ResumeSummaryResponse;
import com.careerfit.resume.dto.ResumeUploadResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 이력서 수정 = 새 버전 (3-05). 진짜 DB 로 확인.
 * 테스트용 이력서 · 줄 · 공고 · 분석은 모두 가짜 값이고, 끝나면 만든 회원 · 공고를 지운다.
 */
@SpringBootTest
class ResumeRevisionServiceTest {

    @Autowired
    ResumeService resumeService;

    @Autowired
    ResumeFileStore fileStore;

    @Autowired
    JdbcTemplate jdbc;

    Long me;
    Long other;

    @BeforeEach
    void setUp() {
        me = createUser("me");
        other = createUser("other");
    }

    @AfterEach
    void tearDown() {
        jdbc.queryForList("SELECT id FROM resumes WHERE user_id IN (?, ?)", Long.class, me, other)
                .forEach(fileStore::delete);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", me, other);
        jdbc.update("DELETE FROM job_postings WHERE external_id LIKE 'REV-TEST-%'");
        jdbc.update("DELETE FROM companies WHERE saramin_company_id LIKE 'REV-TEST-%'");
    }

    @Test
    void 수정하면_새_이력서_줄과_보낸_줄이_생기고_예전_것은_그대로() {
        ResumeSummaryResponse original = upload(me, "2026 하반기 백엔드");
        insertItem(original.id(), "career", "예전 경력 줄");

        ResumeRevisionResponse revised = resumeService.revise(me, original.id(), request("2026 하반기 백엔드 (수정)",
                new ResumeItemInput("career", "  학과 전산실 근로 6개월  "),
                new ResumeItemInput("project", "쇼핑몰 API\n- 결제 담당"),
                new ResumeItemInput("skill", "Java")));

        assertThat(revised.id()).isNotEqualTo(original.id());
        assertThat(revised.title()).isEqualTo("2026 하반기 백엔드 (수정)");
        assertThat(revised.fileUrl()).isNull();          // PDF 는 예전 버전 것이라 안 붙임
        assertThat(revised.itemsCount()).isEqualTo(3);
        assertThat(revised.createdAt().getOffset().getId()).isEqualTo("+09:00");
        assertThat(itemsOf(revised.id())).extracting(m -> m.get("type"), m -> m.get("content")).containsExactly(
                tuple("career", "학과 전산실 근로 6개월"),   // 앞뒤 공백은 뺌
                tuple("project", "쇼핑몰 API\n- 결제 담당"),
                tuple("skill", "Java"));

        // 예전 버전은 제목 · 파일 · 줄 모두 그대로
        assertThat(jdbc.queryForObject("SELECT title FROM resumes WHERE id = ?", String.class, original.id()))
                .isEqualTo("2026 하반기 백엔드");
        assertThat(jdbc.queryForObject("SELECT file_url FROM resumes WHERE id = ?", String.class, original.id()))
                .isEqualTo(original.fileUrl());
        assertThat(fileStore.open(original.id())).isPresent();
        assertThat(itemsOf(original.id())).extracting(m -> m.get("content")).containsExactly("예전 경력 줄");
    }

    @Test
    void 대표를_고치면_suggest_primary_true이고_대표는_안_바뀐다() {
        ResumeSummaryResponse primary = upload(me, "대표");   // 첫 이력서라 자동 대표 (2-09)

        ResumeRevisionResponse revised = resumeService.revise(me, primary.id(), request(null, skill("Java")));

        assertThat(revised.suggestPrimary()).isTrue();
        assertThat(revised.isPrimary()).isFalse();
        assertThat(primaryOf(me)).isEqualTo(primary.id());
    }

    @Test
    void 대표가_아닌_이력서를_고치면_suggest_primary_false() {
        ResumeSummaryResponse primary = upload(me, "대표");
        ResumeSummaryResponse second = upload(me, "두 번째");

        ResumeRevisionResponse revised = resumeService.revise(me, second.id(), request(null, skill("Java")));

        assertThat(revised.suggestPrimary()).isFalse();
        assertThat(primaryOf(me)).isEqualTo(primary.id());
    }

    @Test
    void 대표가_없으면_suggest_primary_true이고_대표는_그대로_비어_있다() {
        ResumeSummaryResponse resume = upload(me, "이력서");
        jdbc.update("UPDATE users SET primary_resume_id = NULL WHERE id = ?", me);

        ResumeRevisionResponse revised = resumeService.revise(me, resume.id(), request(null, skill("Java")));

        assertThat(revised.suggestPrimary()).isTrue();
        assertThat(primaryOf(me)).isNull();
    }

    @Test
    void 제목을_안_보내거나_빈칸이면_고친_이력서_제목을_쓰고_앞뒤_공백은_뺀다() {
        ResumeSummaryResponse original = upload(me, "2026 하반기 백엔드");

        assertThat(resumeService.revise(me, original.id(), request(null, skill("Java"))).title())
                .isEqualTo("2026 하반기 백엔드");
        assertThat(resumeService.revise(me, original.id(), request("   ", skill("Java"))).title())
                .isEqualTo("2026 하반기 백엔드");
        assertThat(resumeService.revise(me, original.id(), request("  새 제목  ", skill("Java"))).title())
                .isEqualTo("새 제목");
    }

    @Test
    void 예전_분석은_예전_이력서를_가리킨다() {
        ResumeSummaryResponse original = upload(me, "이력서");
        Long analysisId = insertAnalysis(me, original.id());

        ResumeRevisionResponse revised = resumeService.revise(me, original.id(), request(null, skill("Java")));

        assertThat(jdbc.queryForObject("SELECT resume_id FROM analyses WHERE id = ?", Long.class, analysisId))
                .isEqualTo(original.id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM analyses WHERE resume_id = ?", Long.class, revised.id()))
                .isZero();
    }

    @Test
    void 고친_버전을_다시_고칠_수_있고_목록에_둘_다_보인다() {
        ResumeSummaryResponse original = upload(me, "이력서");
        ResumeRevisionResponse v2 = resumeService.revise(me, original.id(), request("v2", skill("Java")));
        ResumeRevisionResponse v3 = resumeService.revise(me, v2.id(), request("v3", skill("Java"), skill("Spring")));

        assertThat(resumeService.list(me)).extracting(ResumeSummaryResponse::id)
                .containsExactly(v3.id(), v2.id(), original.id());
        assertThat(v3.itemsCount()).isEqualTo(2);
    }

    @Test
    void 남의_이력서는_403_없으면_404이고_아무것도_안_생긴다() {
        ResumeSummaryResponse others = upload(other, "남의 이력서");

        assertThatThrownBy(() -> resumeService.revise(me, others.id(), request(null, skill("Java"))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() -> resumeService.revise(me, Long.MAX_VALUE, request(null, skill("Java"))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resumes WHERE user_id = ?", Long.class, me)).isZero();
    }

    private static ResumeRevisionRequest request(String title, ResumeItemInput... items) {
        return new ResumeRevisionRequest(title, List.of(items));
    }

    private static ResumeItemInput skill(String content) {
        return new ResumeItemInput("skill", content);
    }

    private List<Map<String, Object>> itemsOf(Long resumeId) {
        return jdbc.queryForList("SELECT type, content FROM resume_items WHERE resume_id = ? ORDER BY id", resumeId);
    }

    private void insertItem(Long resumeId, String type, String content) {
        jdbc.update("INSERT INTO resume_items (resume_id, type, content) VALUES (?, ?, ?)", resumeId, type, content);
    }

    /** 분석 한 줄을 만들려면 공고 → 부문이 필요해서 가짜 기업 · 공고 · 부문을 같이 만든다 */
    private Long insertAnalysis(Long userId, Long resumeId) {
        String key = "REV-TEST-" + System.nanoTime();
        Long companyId = jdbc.queryForObject(
                "INSERT INTO companies (saramin_company_id, name) VALUES (?, '테스트 기업') RETURNING id", Long.class, key);
        Long postingId = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title)
                VALUES (?, ?, 'https://example.test/posting', '테스트 공고') RETURNING id
                """, Long.class, companyId, key);
        Long positionId = jdbc.queryForObject(
                "INSERT INTO positions (job_posting_id, name) VALUES (?, '백엔드') RETURNING id", Long.class, postingId);
        return jdbc.queryForObject("""
                INSERT INTO analyses (user_id, position_id, resume_id, score) VALUES (?, ?, ?, 70) RETURNING id
                """, Long.class, userId, positionId, resumeId);
    }

    private Long primaryOf(Long userId) {
        return jdbc.queryForObject("SELECT primary_resume_id FROM users WHERE id = ?", Long.class, userId);
    }

    private ResumeSummaryResponse upload(Long userId, String title) {
        ResumeUploadResponse r = uploadFull(userId, title);
        return new ResumeSummaryResponse(r.id(), r.title(), r.fileUrl(), r.isPrimary(), r.itemsCount(), r.createdAt(), r.ocr());
    }

    private ResumeUploadResponse uploadFull(Long userId, String title) {
        MockMultipartFile file = new MockMultipartFile("file", "resume.pdf", "application/pdf", PdfUploadTest.PDF);
        return resumeService.upload(userId, PdfUpload.of(file, title));
    }

    private Long createUser(String name) {
        String email = name + "-" + System.nanoTime() + "@revision.careerfit.test";
        return jdbc.queryForObject(
                "INSERT INTO users (email, name, password_hash) VALUES (?, ?, 'x') RETURNING id", Long.class, email, name);
    }
}
