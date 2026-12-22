package com.careerfit.resume.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;

import com.careerfit.global.aiclient.ResumeParseResult;
import com.careerfit.global.aiclient.ResumeParserClient;
import com.careerfit.global.auth.OwnerCheck;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.recommend.dto.EmbeddingNeededEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.RecalculationNeededEvent;
import com.careerfit.resume.dto.ResumeDetailResponse;
import com.careerfit.resume.dto.ResumeItemInput;
import com.careerfit.resume.dto.ResumeRevisionRequest;
import com.careerfit.resume.dto.ResumeRevisionResponse;
import com.careerfit.resume.dto.ResumeSummaryResponse;
import com.careerfit.resume.dto.ResumeUploadResponse;
import com.careerfit.resume.entity.Resume;
import com.careerfit.resume.repository.ResumeItemJdbcRepository;
import com.careerfit.resume.repository.ResumeQueryRepository;
import com.careerfit.resume.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 이력서 업로드 · 목록 · 삭제 (2-08), 대표 이력서 (2-09), 이력서 수정 = 새 버전 (3-05), 줄 나누기 · 상세 (3-04).
 * DB 줄과 디스크 파일을 같이 다루므로, 트랜잭션 결과에 맞춰 파일을 정리한다.
 * - 업로드: AI 서버로 줄 나누기 → (트랜잭션) 줄 저장 → 파일 저장 → file_url 기록 → 이력서 줄 저장.
 *   트랜잭션이 실패하면 저장한 파일을 지움
 * - 삭제: 줄 삭제가 커밋된 뒤에 파일을 지움 (커밋 전에 지웠다가 롤백되면 파일만 사라지므로)
 */
@Service
@RequiredArgsConstructor
public class ResumeService {

    private final UserRepository users;
    private final ResumeRepository resumes;
    private final ResumeQueryRepository resumeQueries;
    private final ResumeItemJdbcRepository resumeItems;
    private final ResumeFileStore fileStore;
    private final ResumeParserClient resumeParser;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;

    /**
     * AI 서버 호출(최대 수십 초)은 DB 연결을 잡고 기다리지 않게 트랜잭션 밖에서 먼저 한다.
     * 줄 나누기가 실패해도 (AI 서버 꺼짐, 스캔 PDF 등) 업로드는 성공하고 줄 0개 → 회원이 수정(3-05)으로 직접 넣음.
     * 실패했는지와 이유는 응답의 parse_status, parse_reason 으로 알려 줌 (명세 ResumeSummary 에 추가한 칸).
     */
    public ResumeUploadResponse upload(Long userId, PdfUpload upload) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → /me 와 같이 401
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        byte[] pdf;
        try {
            pdf = upload.file().getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ResumeParseResult parsed = resumeParser.parse(pdf);
        ResumeSummaryResponse saved = tx.execute(status -> save(userId, upload.title(), pdf, parsed));
        return parsed.status() == ResumeParseResult.Status.OK
                ? ResumeUploadResponse.of(saved, "ok", null)
                : ResumeUploadResponse.of(saved, "failed", parsed.reason());
    }

    private ResumeSummaryResponse save(Long userId, String title, byte[] pdf, ResumeParseResult parsed) {
        Resume resume = resumes.saveAndFlush(new Resume(userId, title, parsed.ocr()));
        Long resumeId = resume.getId();

        afterRollback(() -> fileStore.delete(resumeId));
        try (InputStream content = new ByteArrayInputStream(pdf)) {
            resume.attachFile(fileStore.save(resumeId, content));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        resumes.flush();

        // 대표가 없으면 (첫 이력서, 또는 대표를 지운 뒤) 이 이력서가 대표 (2-09) → 추천 다시 계산 (5-01)
        if (users.setPrimaryResumeIfEmpty(userId, resumeId) > 0) {
            events.publishEvent(new RecalculationNeededEvent(userId));
        }

        resumeItems.insertAll(resumeId, parsed.items().stream()
                .map(item -> new ResumeItemInput(item.type(), item.content()))
                .toList());
        // 줄(과 이력서) 좌표는 커밋된 뒤 뒤에서 채움 (4-02). 줄이 0개여도 이력서 좌표는 필요해서 보냄
        events.publishEvent(new EmbeddingNeededEvent(EmbeddingScope.RESUME));
        return resumeQueries.findOne(userId, resumeId).orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<ResumeSummaryResponse> list(Long userId) {
        return resumeQueries.findAllByUser(userId);
    }

    /**
     * 줄 · 추천 · 분석은 DB 가 cascade 로 지우고, 대표였다면 users.primary_resume_id 는 DB 가 NULL 로 바꾼다
     * (V2 스키마의 ON DELETE CASCADE / SET NULL).
     */
    @Transactional
    public void delete(Long userId, Long resumeId) {
        Resume resume = findOwned(userId, resumeId);
        boolean wasPrimary = resumeId.equals(users.findPrimaryResumeId(userId));
        resumes.delete(resume);
        resumes.flush();
        // 대표였으면 이 이력서로 계산한 추천은 cascade 로 지워졌고, 이제 가입 폼으로 다시 계산한다 (5-01)
        if (wasPrimary) {
            events.publishEvent(new RecalculationNeededEvent(userId));
        }
        afterCommit(() -> fileStore.delete(resumeId));
    }

    /**
     * 대표 이력서 지정 (2-09). 없으면 404, 남의 것이면 403 NOT_YOUR_RESUME.
     * 바꾼 뒤 커밋되면 추천을 다시 계산한다 (5-01).
     */
    @Transactional
    public Long setPrimary(Long userId, Long resumeId) {
        Resume resume = resumes.findById(resumeId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!resume.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NOT_YOUR_RESUME);
        }
        // 확인과 UPDATE 사이에 이력서가 지워졌으면 0줄 → 404
        // 지우는 중(커밋 전)이었으면 UPDATE 는 되지만 삭제가 커밋되면서 외래키 검사에 걸림 → 이것도 404
        int updated;
        try {
            updated = users.setPrimaryResume(userId, resumeId);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (updated == 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        events.publishEvent(new RecalculationNeededEvent(userId));
        return resumeId;
    }

    /**
     * 이력서 수정 (3-05). 제자리에서 고치지 않고 새 resumes 줄 + 보낸 줄(resume_items)로 새 버전을 만든다.
     * 예전 버전과 그 줄 · 분석은 그대로 남으므로, 예전 분석은 계속 예전 이력서를 가리킨다.
     * - 없으면 404, 남의 것이면 403
     * - 제목이 없거나 빈칸이면 고친 이력서의 제목을 그대로 씀
     * - PDF 는 예전 버전 것이라 새 버전에는 붙이지 않음 (file_url = null)
     * - 대표는 바꾸지 않고, 고친 이력서가 대표였거나 대표가 없으면 suggest_primary = true 로 물어봄
     */
    @Transactional
    public ResumeRevisionResponse revise(Long userId, Long resumeId, ResumeRevisionRequest request) {
        Resume original = findOwned(userId, resumeId);
        String title = request.title() == null || request.title().isBlank()
                ? original.getTitle()
                : request.title().strip();

        Resume revision = resumes.saveAndFlush(new Resume(userId, title));
        resumeItems.insertAll(revision.getId(), request.items());
        // 새 버전의 이력서 · 줄 좌표는 커밋된 뒤 채운다 (4-02)
        events.publishEvent(new EmbeddingNeededEvent(EmbeddingScope.RESUME));

        Long primaryResumeId = users.findPrimaryResumeId(userId);
        boolean suggestPrimary = primaryResumeId == null || primaryResumeId.equals(resumeId);

        ResumeSummaryResponse summary = resumeQueries.findOne(userId, revision.getId()).orElseThrow();
        return ResumeRevisionResponse.of(summary, suggestPrimary);
    }

    /** 이력서 상세 + 줄 (3-04). 없으면 404, 남의 것이면 403 */
    @Transactional(readOnly = true)
    public ResumeDetailResponse detail(Long userId, Long resumeId) {
        findOwned(userId, resumeId);
        ResumeSummaryResponse summary = resumeQueries.findOne(userId, resumeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        return ResumeDetailResponse.of(summary, resumeItems.findAllByResume(resumeId));
    }

    /** 본인 이력서 PDF. 줄은 있는데 파일이 없으면 (직접 지운 경우 등) 404 */
    @Transactional(readOnly = true)
    public ResumeFile file(Long userId, Long resumeId) {
        Resume resume = findOwned(userId, resumeId);
        Path path = fileStore.open(resumeId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        return new ResumeFile(resume.getTitle(), path);
    }

    public record ResumeFile(String title, Path path) {
    }

    private Resume findOwned(Long userId, Long resumeId) {
        Resume resume = resumes.findById(resumeId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        OwnerCheck.validate(resume.getUserId(), userId);
        return resume;
    }

    private static void afterRollback(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    action.run();
                }
            }
        });
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
