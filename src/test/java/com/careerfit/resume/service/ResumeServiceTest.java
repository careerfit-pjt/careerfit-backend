package com.careerfit.resume.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;

import java.nio.file.Files;
import java.util.List;

import com.careerfit.global.aiclient.ResumeParseResult;
import com.careerfit.global.aiclient.ResumeParseResult.Item;
import com.careerfit.global.aiclient.ResumeParserClient;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.resume.dto.ResumeDetailResponse;
import com.careerfit.resume.dto.ResumeItemResponse;
import com.careerfit.resume.dto.ResumeSummaryResponse;
import com.careerfit.resume.dto.ResumeUploadResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import com.careerfit.recommend.dto.EmbeddingNeededEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 진짜 DB + 디스크로 확인 (2-08).
 * 파일 정리가 커밋 · 롤백 뒤에 일어나는지 봐야 해서 테스트에 @Transactional 을 붙이지 않고,
 * 끝나면 만든 회원을 지운다 (resumes · resume_items 는 cascade 로 같이 지워짐).
 */
@SpringBootTest
@RecordApplicationEvents
class ResumeServiceTest {

    @Autowired
    ApplicationEvents applicationEvents;

    @Autowired
    ResumeService resumeService;

    @Autowired
    ResumeFileStore fileStore;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    UserRepository users;

    /** 진짜 AI 서버 대신. 따로 정하지 않으면 '못 읽음'(줄 0개) */
    @MockitoBean
    ResumeParserClient resumeParser;

    Long me;
    Long other;

    @BeforeEach
    void setUp() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.failed("no_text"));
        me = createUser("me");
        other = createUser("other");
    }

    @AfterEach
    void tearDown() {
        List<Long> resumeIds = jdbc.queryForList(
                "SELECT id FROM resumes WHERE user_id IN (?, ?)", Long.class, me, other);
        resumeIds.forEach(fileStore::delete);
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", me, other);
    }

    @Test
    void 업로드하면_줄과_파일이_저장되고_요약을_돌려준다() throws Exception {
        ResumeSummaryResponse saved = upload(me, "2026 하반기 백엔드");

        assertThat(saved.title()).isEqualTo("2026 하반기 백엔드");
        assertThat(saved.fileUrl()).isEqualTo("/files/resumes/" + saved.id() + ".pdf");
        assertThat(saved.isPrimary()).isTrue();    // 첫 이력서라 자동으로 대표 (2-09)
        assertThat(saved.itemsCount()).isZero();   // 줄 나누기는 3-04
        assertThat(saved.createdAt().getOffset().getId()).isEqualTo("+09:00");
        assertThat(jdbc.queryForObject("SELECT file_url FROM resumes WHERE id = ?", String.class, saved.id()))
                .isEqualTo(saved.fileUrl());
        assertThat(Files.readAllBytes(fileStore.open(saved.id()).orElseThrow())).isEqualTo(PdfUploadTest.PDF);
    }

    @Test
    void 트랜잭션이_롤백되면_저장한_파일도_지운다() {
        Long[] resumeId = new Long[1];

        tx.executeWithoutResult(status -> {
            resumeId[0] = upload(me, "롤백").id();
            assertThat(fileStore.open(resumeId[0])).isPresent();
            status.setRollbackOnly();
        });

        assertThat(fileStore.open(resumeId[0])).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resumes WHERE id = ?", Long.class, resumeId[0]))
                .isZero();
    }

    @Test
    void 없는_회원이면_401이고_아무것도_안_남는다() {
        Long ghost = createUser("ghost");
        jdbc.update("DELETE FROM users WHERE id = ?", ghost);

        assertThatThrownBy(() -> upload(ghost, "x"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resumes WHERE user_id = ?", Long.class, ghost)).isZero();
    }

    @Test
    void 목록은_내_이력서만_최근_것부터_대표와_줄_수를_붙여서() {
        ResumeSummaryResponse first = upload(me, "첫 번째");
        ResumeSummaryResponse second = upload(me, "두 번째");
        upload(other, "남의 이력서");
        jdbc.update("INSERT INTO resume_items (resume_id, type, content) VALUES (?, 'skill', 'Java'), (?, 'skill', 'Spring')",
                first.id(), first.id());

        List<ResumeSummaryResponse> list = resumeService.list(me);

        assertThat(list).extracting(ResumeSummaryResponse::id).containsExactly(second.id(), first.id());
        assertThat(list).extracting(ResumeSummaryResponse::isPrimary).containsExactly(false, true);
        assertThat(list).extracting(ResumeSummaryResponse::itemsCount).containsExactly(0L, 2L);
    }

    @Test
    void 이력서가_없으면_빈_목록() {
        assertThat(resumeService.list(me)).isEmpty();
    }

    @Test
    void 대표_이력서를_지우면_줄_파일_대표가_같이_비워진다() {
        ResumeSummaryResponse resume = upload(me, "대표");
        assertThat(primaryOf(me)).isEqualTo(resume.id());
        jdbc.update("INSERT INTO resume_items (resume_id, type, content) VALUES (?, 'skill', 'Java')", resume.id());

        resumeService.delete(me, resume.id());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resumes WHERE id = ?", Long.class, resume.id())).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resume_items WHERE resume_id = ?", Long.class, resume.id()))
                .isZero();
        assertThat(primaryOf(me)).isNull();
        assertThat(fileStore.open(resume.id())).isEmpty();
    }

    @Test
    void 남의_이력서는_지울_수_없고_파일도_그대로() {
        ResumeSummaryResponse resume = upload(other, "남의 이력서");

        assertThatThrownBy(() -> resumeService.delete(me, resume.id()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resumes WHERE id = ?", Long.class, resume.id())).isOne();
        assertThat(fileStore.open(resume.id())).isPresent();
    }

    @Test
    void 없는_이력서를_지우면_404() {
        assertThatThrownBy(() -> resumeService.delete(me, Long.MAX_VALUE))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void PDF_보기는_본인만_되고_파일이_없으면_404() {
        ResumeSummaryResponse resume = upload(me, "내 이력서");

        assertThat(resumeService.file(me, resume.id()).title()).isEqualTo("내 이력서");
        assertThatThrownBy(() -> resumeService.file(other, resume.id()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));

        fileStore.delete(resume.id());
        assertThatThrownBy(() -> resumeService.file(me, resume.id()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void 제목에_NULL_문자가_섞이면_400() {
        assertThatThrownBy(() -> upload(me, "a\u0000b"))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(e.getDetails()).containsKey("title");
                });
    }

    // ── 대표 이력서 (2-09) ──

    @Test
    void 첫_이력서만_자동으로_대표가_되고_두_번째는_아니다() {
        ResumeSummaryResponse first = upload(me, "첫 번째");
        ResumeSummaryResponse second = upload(me, "두 번째");

        assertThat(first.isPrimary()).isTrue();
        assertThat(second.isPrimary()).isFalse();
        assertThat(primaryOf(me)).isEqualTo(first.id());
    }

    @Test
    void 대표를_지운_뒤_올린_이력서가_새_대표() {
        ResumeSummaryResponse first = upload(me, "첫 번째");
        ResumeSummaryResponse second = upload(me, "두 번째");
        resumeService.delete(me, first.id());

        ResumeSummaryResponse third = upload(me, "세 번째");

        assertThat(third.isPrimary()).isTrue();
        assertThat(resumeService.list(me)).extracting(ResumeSummaryResponse::id, ResumeSummaryResponse::isPrimary)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(third.id(), true),
                        org.assertj.core.groups.Tuple.tuple(second.id(), false));
    }

    @Test
    void 대표를_바꾸면_대표는_항상_하나() {
        ResumeSummaryResponse first = upload(me, "첫 번째");
        ResumeSummaryResponse second = upload(me, "두 번째");

        assertThat(resumeService.setPrimary(me, second.id())).isEqualTo(second.id());
        assertThat(resumeService.setPrimary(me, second.id())).isEqualTo(second.id());   // 같은 것을 다시 골라도 됨

        assertThat(primaryOf(me)).isEqualTo(second.id());
        assertThat(resumeService.list(me)).filteredOn(ResumeSummaryResponse::isPrimary)
                .extracting(ResumeSummaryResponse::id).containsExactly(second.id());
        assertThat(first.id()).isNotEqualTo(second.id());
    }

    @Test
    void 남의_이력서는_대표로_못_정하고_내_대표는_그대로() {
        ResumeSummaryResponse mine = upload(me, "내 것");
        ResumeSummaryResponse others = upload(other, "남의 것");

        assertThatThrownBy(() -> resumeService.setPrimary(me, others.id()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_YOUR_RESUME));
        assertThat(primaryOf(me)).isEqualTo(mine.id());
        assertThat(primaryOf(other)).isEqualTo(others.id());
    }

    @Test
    void 없는_이력서를_대표로_고르면_404() {
        assertThatThrownBy(() -> resumeService.setPrimary(me, Long.MAX_VALUE))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThat(primaryOf(me)).isNull();
    }

    @Test
    void 첫_이력서를_동시에_여러_개_올려도_대표는_하나() throws Exception {
        int count = 4;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(count);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        List<java.util.concurrent.Future<ResumeSummaryResponse>> futures = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            String title = "동시 " + i;
            futures.add(pool.submit(() -> {
                start.await();
                return upload(me, title);
            }));
        }
        start.countDown();
        List<ResumeSummaryResponse> results = new java.util.ArrayList<>();
        for (var future : futures) {
            results.add(future.get(30, java.util.concurrent.TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(results).filteredOn(ResumeSummaryResponse::isPrimary).hasSize(1);
        Long primary = primaryOf(me);
        assertThat(results).filteredOn(ResumeSummaryResponse::isPrimary)
                .extracting(ResumeSummaryResponse::id).containsExactly(primary);
    }

    @Test
    void 대표를_바꾸는_사이_이름을_바꿔도_대표는_그대로() throws Exception {
        ResumeSummaryResponse first = upload(me, "첫 번째");
        ResumeSummaryResponse second = upload(me, "두 번째");
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor();

        tx.executeWithoutResult(status -> {
            User user = users.findById(me).orElseThrow();   // 대표 = 첫 번째일 때 읽어 둠
            try {
                // 다른 요청이 대표를 두 번째로 바꾸고 커밋
                pool.submit(() -> resumeService.setPrimary(me, second.id())).get(30, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            user.changeName("새 이름");   // 읽어 둔 User 로 이름만 바꿔서 커밋
        });
        pool.shutdown();

        assertThat(primaryOf(me)).isEqualTo(second.id());
        assertThat(jdbc.queryForObject("SELECT name FROM users WHERE id = ?", String.class, me)).isEqualTo("새 이름");
        assertThat(first.id()).isNotEqualTo(second.id());
    }

    @Test
    void 지우는_중인_이력서를_대표로_고르면_404() throws Exception {
        upload(me, "대표");
        ResumeSummaryResponse deleting = upload(me, "지우는 중");
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch deleted = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch commit = new java.util.concurrent.CountDownLatch(1);

        // 삭제: 지운 뒤 커밋하지 않고 기다림
        java.util.concurrent.Future<?> deleteTx = pool.submit(() -> tx.executeWithoutResult(status -> {
            resumeService.delete(me, deleting.id());
            deleted.countDown();
            try {
                commit.await(30, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }));
        assertThat(deleted.await(30, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        // 대표 지정: 아직 커밋 전이라 이력서가 보이고, 외래키 검사에서 삭제 커밋을 기다림
        java.util.concurrent.Future<Long> setPrimary = pool.submit(() -> resumeService.setPrimary(me, deleting.id()));
        waitUntilBlockedOnLock();
        commit.countDown();
        deleteTx.get(30, java.util.concurrent.TimeUnit.SECONDS);
        pool.shutdown();

        assertThatThrownBy(() -> setPrimary.get(30, java.util.concurrent.TimeUnit.SECONDS))
                .hasCauseInstanceOf(BusinessException.class)
                .cause().satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThat(primaryOf(me)).isNotEqualTo(deleting.id());
    }

    /** 다른 트랜잭션의 UPDATE users 가 락을 기다리기 시작할 때까지 */
    private void waitUntilBlockedOnLock() throws InterruptedException {
        for (int i = 0; i < 300; i++) {
            Integer waiting = jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                    WHERE wait_event_type = 'Lock' AND query ILIKE '%primary_resume_id%'
                    """, Integer.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("대표 지정이 락을 기다리지 않음");
    }

    private Long primaryOf(Long userId) {
        return jdbc.queryForObject("SELECT primary_resume_id FROM users WHERE id = ?", Long.class, userId);
    }

    // ── 줄 나누기 · 상세 (3-04) ──

    @Test
    void 업로드하면_AI가_나눈_줄을_적힌_순서대로_저장하고_줄_수를_돌려준다() {
        given(resumeParser.parse(PdfUploadTest.PDF)).willReturn(ResumeParseResult.ok(List.of(
                new Item("career", "새빛소프트 플랫폼팀 2021.07 ~ 2025.09"),
                new Item("project", "독서 기록 앱"),
                new Item("skill", "Java, Spring"))));

        ResumeUploadResponse saved = uploadFull(me, "백엔드");

        assertThat(saved.itemsCount()).isEqualTo(3);
        assertThat(saved.parseStatus()).isEqualTo("ok");
        assertThat(saved.parseReason()).isNull();
        ResumeDetailResponse detail = resumeService.detail(me, saved.id());
        assertThat(detail.id()).isEqualTo(saved.id());
        assertThat(detail.title()).isEqualTo("백엔드");
        assertThat(detail.fileUrl()).isEqualTo(saved.fileUrl());
        assertThat(detail.isPrimary()).isTrue();
        assertThat(detail.items()).extracting(ResumeItemResponse::type).containsExactly("career", "project", "skill");
        assertThat(detail.items()).extracting(ResumeItemResponse::content)
                .containsExactly("새빛소프트 플랫폼팀 2021.07 ~ 2025.09", "독서 기록 앱", "Java, Spring");
        assertThat(detail.items()).extracting(ResumeItemResponse::id).isSorted();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resume_items WHERE resume_id = ? AND embedding IS NULL",
                Long.class, saved.id())).isEqualTo(3);   // 좌표는 4단계(임베딩)에서
    }

    @Test
    void 업로드하면_이력서_좌표_채우기를_알린다() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.ok(List.of(new Item("skill", "Java"))));

        upload(me, "좌표");

        assertThat(applicationEvents.stream(EmbeddingNeededEvent.class))
                .containsExactly(new EmbeddingNeededEvent(EmbeddingScope.RESUME));
    }

    @Test
    void 줄_나누기가_실패해도_업로드는_되고_줄은_0개() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.failed("ai_unavailable"));

        ResumeUploadResponse saved = uploadFull(me, "AI 꺼짐");

        assertThat(saved.itemsCount()).isZero();
        assertThat(saved.parseStatus()).isEqualTo("failed");
        assertThat(saved.parseReason()).isEqualTo("ai_unavailable");
        assertThat(fileStore.open(saved.id())).isPresent();
        assertThat(resumeService.detail(me, saved.id()).items()).isEmpty();
    }

    @Test
    void 없는_회원이면_AI_서버를_부르지_않는다() {
        Long ghost = createUser("ghost2");
        jdbc.update("DELETE FROM users WHERE id = ?", ghost);
        willAnswer(invocation -> {
            throw new AssertionError("AI 서버를 부르면 안 됨");
        }).given(resumeParser).parse(any());

        assertThatThrownBy(() -> upload(ghost, "x")).isInstanceOf(BusinessException.class);
    }

    @Test
    void AI_서버를_기다리는_동안에는_트랜잭션이_없다() {
        boolean[] inTransaction = new boolean[1];
        willAnswer(invocation -> {
            inTransaction[0] = org.springframework.transaction.support.TransactionSynchronizationManager
                    .isActualTransactionActive();
            return ResumeParseResult.failed("no_text");
        }).given(resumeParser).parse(any());

        upload(me, "트랜잭션 밖");

        assertThat(inTransaction[0]).isFalse();
    }

    @Test
    void 줄을_저장하다_실패하면_이력서와_파일도_남지_않는다() {
        // DB CHECK 에 걸리는 종류 → 트랜잭션 롤백
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.ok(List.of(new Item("intro", "자기소개"))));

        assertThatThrownBy(() -> upload(me, "롤백")).isInstanceOf(RuntimeException.class);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM resumes WHERE user_id = ?", Long.class, me)).isZero();
        assertThat(primaryOf(me)).isNull();
    }

    @Test
    void 상세는_본인만_보고_없으면_404() {
        ResumeSummaryResponse resume = upload(me, "내 이력서");

        assertThatThrownBy(() -> resumeService.detail(other, resume.id()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> resumeService.detail(me, Long.MAX_VALUE))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void 상세의_줄은_수정본이면_수정본_줄() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.ok(List.of(new Item("skill", "Java"))));
        ResumeSummaryResponse original = upload(me, "원본");
        Long revisionId = resumeService.revise(me, original.id(), new com.careerfit.resume.dto.ResumeRevisionRequest(
                null, List.of(new com.careerfit.resume.dto.ResumeItemInput("skill", "Java, Kotlin")))).id();

        assertThat(resumeService.detail(me, original.id()).items()).extracting(ResumeItemResponse::content)
                .containsExactly("Java");
        assertThat(resumeService.detail(me, revisionId).items()).extracting(ResumeItemResponse::content)
                .containsExactly("Java, Kotlin");
        assertThat(resumeService.detail(me, revisionId).fileUrl()).isNull();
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
        String email = name + "-" + System.nanoTime() + "@resume.careerfit.test";
        return jdbc.queryForObject(
                "INSERT INTO users (email, name, password_hash) VALUES (?, ?, 'x') RETURNING id", Long.class, email, name);
    }

    // ── OCR 표시 (V5) ──

    @Test
    void OCR_로_읽은_이력서는_업로드_목록_상세_모두_ocr_true() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.ok(List.of(new Item("skill", "Java")), true));

        ResumeUploadResponse saved = uploadFull(me, "스캔본");

        assertThat(saved.ocr()).isTrue();
        assertThat(resumeService.detail(me, saved.id()).ocr()).isTrue();
        assertThat(resumeService.list(me)).filteredOn(r -> r.id().equals(saved.id()))
                .extracting(ResumeSummaryResponse::ocr).containsExactly(true);
        assertThat(jdbc.queryForObject("SELECT ocr FROM resumes WHERE id = ?", Boolean.class, saved.id())).isTrue();
    }

    @Test
    void 글자_PDF_와_정리_실패는_ocr_false() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.ok(List.of(new Item("skill", "Java"))));
        assertThat(uploadFull(me, "글자").ocr()).isFalse();

        given(resumeParser.parse(any())).willReturn(ResumeParseResult.failed("ai_unavailable"));
        ResumeUploadResponse failed = uploadFull(me, "실패");
        assertThat(failed.ocr()).isFalse();
        assertThat(resumeService.detail(me, failed.id()).ocr()).isFalse();
    }

    @Test
    void OCR_이력서를_직접_고친_새_버전은_ocr_false() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.ok(List.of(new Item("skill", "Jvaa")), true));
        ResumeUploadResponse original = uploadFull(me, "스캔본");

        var revised = resumeService.revise(me, original.id(), new com.careerfit.resume.dto.ResumeRevisionRequest(
                null, List.of(new com.careerfit.resume.dto.ResumeItemInput("skill", "Java"))));

        assertThat(revised.ocr()).isFalse();
        assertThat(resumeService.detail(me, revised.id()).ocr()).isFalse();
        assertThat(resumeService.detail(me, original.id()).ocr()).isTrue();   // 예전 버전은 그대로
    }
}
