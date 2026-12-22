package com.careerfit.coverletter.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.careerfit.analysis.repository.AnalysisRepository;
import com.careerfit.coverletter.dto.CoverLetterFeedbackResponse;
import com.careerfit.coverletter.dto.CoverLetterFeedbackResponse.PositionRef;
import com.careerfit.coverletter.entity.CoverLetter;
import com.careerfit.coverletter.repository.CoverLetterRepository;
import com.careerfit.coverletter.repository.FeedbackSourceRepository;
import com.careerfit.coverletter.repository.FeedbackSourceRepository.PositionCandidate;
import com.careerfit.global.aiclient.AiFeedbackClient;
import com.careerfit.global.aiclient.dto.FeedbackRequest;
import com.careerfit.global.aiclient.dto.FeedbackRequest.CoverLetterText;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.auth.OwnerCheck;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 자소서 첨삭 (6-05): 연결된 공고의 부문 요건 · 대표 이력서 · 자소서를 AI 서버로 보내고 첨삭 글을 저장한다.
 * - AI 서버 호출은 트랜잭션 밖에서 한다 (10~30초 기다리는 동안 DB 연결을 잡지 않으려고, 6-02 와 같음)
 * - 다시 부르면 덮어쓴다 (자소서마다 첨삭본 1개)
 * - 대표 이력서가 없거나 정리된 줄이 없으면 가입 폼 태그로 대신한다 (막지 않음)
 */
@Service
@RequiredArgsConstructor
public class CoverLetterFeedbackService {

    private final UserRepository users;
    private final CoverLetterRepository coverLetters;
    private final FeedbackSourceRepository sources;
    private final AnalysisRepository analyses;
    private final FeedbackPositionPicker positionPicker;
    private final AiFeedbackClient aiFeedbackClient;
    private final Clock clock;

    public CoverLetterFeedbackResponse feedback(Long userId, Long id) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → /me 와 같이 401
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        CoverLetter letter = coverLetters.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        OwnerCheck.validate(letter.getUserId(), userId);
        if (letter.getJobPosting() == null) {
            throw new BusinessException(ErrorCode.NOT_LINKED_TO_POSTING);
        }
        // 지연 로딩 프록시라도 번호는 DB 를 다시 읽지 않고 꺼낼 수 있다
        Long jobPostingId = letter.getJobPosting().getId();

        PositionCandidate position = positionPicker.pick(sources.findActivePositions(jobPostingId), letter.getContent())
                .orElseThrow(() -> new BusinessException(ErrorCode.NO_POSITIONS));
        List<Line> requirements = analyses.findActiveRequirements(position.id());

        Long resumeId = users.findPrimaryResumeId(userId);
        List<Line> resumeItems = resumeId == null ? List.of() : analyses.findResumeItems(resumeId);
        if (resumeItems.isEmpty()) {
            resumeId = null;
            resumeItems = sources.findProfileLines(userId);
        }

        String feedback = aiFeedbackClient.feedback(new FeedbackRequest(position.name(), requirements, resumeItems,
                new CoverLetterText(letter.getTitle(), letter.getContent())));

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (sources.saveFeedback(id, userId, letter.getContent(), position.id(), feedback, now) == 0) {
            // 기다리는 사이 지웠으면 404, 본문을 고쳤으면 옛 본문의 첨삭이라 저장하지 않고 409
            throw new BusinessException(coverLetters.existsById(id)
                    ? ErrorCode.COVER_LETTER_CHANGED : ErrorCode.NOT_FOUND);
        }
        return CoverLetterFeedbackResponse.of(feedback, now, new PositionRef(position.id(), position.name()), resumeId);
    }
}
