package com.careerfit.coverletter.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import com.careerfit.coverletter.dto.CoverLetterCreateRequest;
import com.careerfit.coverletter.dto.CoverLetterResponse;
import com.careerfit.coverletter.dto.CoverLetterResponse.PositionRef;
import com.careerfit.coverletter.dto.CoverLetterSummaryResponse;
import com.careerfit.coverletter.dto.CoverLetterUpdateRequest;
import com.careerfit.coverletter.entity.CoverLetter;
import com.careerfit.coverletter.repository.CoverLetterRepository;
import com.careerfit.coverletter.repository.FeedbackSourceRepository;
import com.careerfit.global.auth.OwnerCheck;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.JobPostingRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 자소서 만들기,목록,상세,수정,삭제. 자기 것만 */
@Service
@RequiredArgsConstructor
public class CoverLetterService {

    private final CoverLetterRepository coverLetters;
    private final FeedbackSourceRepository feedbackSources;
    private final JobPostingRepository jobPostings;
    private final UserRepository users;
    private final Clock clock;

    /** POST /cover-letters 공고별 1개, 공통은 여러 개 */
    @Transactional
    public CoverLetterResponse create(Long userId, CoverLetterCreateRequest request) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → 다시 로그인하도록 401 (MeService 와 같은 규칙)
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        JobPosting posting = null;
        if (request.jobPostingId() != null) {
            posting = jobPostings.findById(request.jobPostingId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.JOB_POSTING_NOT_FOUND));
            coverLetters.findByUserIdAndJobPostingId(userId, posting.getId())
                    .ifPresent(existing -> {
                        throw new BusinessException(ErrorCode.COVER_LETTER_EXISTS,
                                Map.of("existing_id", existing.getId()));
                    });
        }

        CoverLetter letter = new CoverLetter(userId, posting, request.title(), request.content(), now());

        // 동시에 두 번 저장하면 둘 다 위의 중복 확인을 지나칠 수 있음 → DB UNIQUE 에러를 409 로
        try {
            return CoverLetterResponse.of(coverLetters.saveAndFlush(letter), null);   // 새 자소서는 첨삭 전
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violation
                    && "uq_cover_letters_user_posting".equals(violation.getConstraintName())) {
                throw new BusinessException(ErrorCode.COVER_LETTER_EXISTS);
            }
            throw e;
        }
    }

    /** GET /cover-letters. job_posting_id 가 있으면 그 공고 것만, common=true 면 공통만, 둘 다 없으면 전체 */
    @Transactional(readOnly = true)
    public List<CoverLetterSummaryResponse> list(Long userId, Long jobPostingId, boolean common) {
        List<CoverLetter> letters;
        if (jobPostingId != null) {
            letters = coverLetters.findByUserIdAndJobPostingId(userId, jobPostingId)
                    .map(List::of)
                    .orElse(List.of());
        } else if (common) {
            letters = coverLetters.findByUserIdAndJobPostingIsNullOrderByUpdatedAtDesc(userId);
        } else {
            letters = coverLetters.findByUserIdOrderByUpdatedAtDesc(userId);
        }
        return letters.stream().map(CoverLetterSummaryResponse::of).toList();
    }

    /** GET /cover-letters/{id} */
    @Transactional(readOnly = true)
    public CoverLetterResponse get(Long userId, Long id) {
        return response(findOwned(userId, id));
    }

    /** PATCH /cover-letters/{id} 제목 & 본문만 업데이트 */
    @Transactional
    public CoverLetterResponse update(Long userId, Long id, CoverLetterUpdateRequest request) {
        CoverLetter letter = findOwned(userId, id);
        letter.edit(request.title(), request.content(), now());
        return response(letter);
    }

    /** DELETE /cover-letters/{id} 첨삭본 같은 행이라 같이 지워짐 */
    @Transactional
    public void delete(Long userId, Long id) {
        // 읽고 나서 지우면 두 번 동시에 지울 때 500 이 나서, 조건을 건 DELETE 한 번으로 지운다
        if (coverLetters.deleteOwned(id, userId) == 0) {
            findOwned(userId, id);   // 없으면 404, 남의 거면 403
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
    }

    /** 상세 응답. 첨삭 기준 부문 이름을 붙인다 (부문 엔티티가 없어서 이름만 SQL 로) */
    private CoverLetterResponse response(CoverLetter letter) {
        Long positionId = letter.getPositionId();
        PositionRef position = positionId == null ? null
                : feedbackSources.findPositionName(positionId).map(name -> new PositionRef(positionId, name)).orElse(null);
        return CoverLetterResponse.of(letter, position);
    }

    /** 없으면 404, 남의 거면 403 */
    private CoverLetter findOwned(Long userId, Long id) {
        CoverLetter letter = coverLetters.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        OwnerCheck.validate(letter.getUserId(), userId);
        return letter;
    }

    /** DB(TIMESTAMPTZ)는 마이크로초까지만 저장해서 맞춰서 자름 */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
