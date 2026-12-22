package com.careerfit.analysis.service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.careerfit.analysis.dto.AnalysisDetailResponse;
import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.analysis.repository.AnalysisRepository;
import com.careerfit.global.aiclient.AiAnalysisClient;
import com.careerfit.global.aiclient.dto.InterviewQuestionRequest;
import com.careerfit.global.aiclient.dto.InterviewQuestionRequest.JudgedRequirement;
import com.careerfit.global.aiclient.dto.VerdictRequest;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
import com.careerfit.global.auth.OwnerCheck;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.resume.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 자세히 분석 실행 (6-02)과 결과 조회 (6-03).
 * 실행: 부문 요건과 대표 이력서 줄을 AI 서버로 보내 판정받고, 그 판정으로 면접 질문을 만들어 함께 저장한다.
 * - AI 서버 호출은 트랜잭션 밖에서 한다 (수십 초 기다리는 동안 DB 연결을 잡지 않으려고)
 * - 판정을 다 받은 뒤에만 저장하므로, 실패해서 다시 눌러도 앞의 실패는 줄을 남기지 않는다
 * - 면접 질문만 실패하면 질문 없이 저장한다 (이미 받은 판정과 점수까지 버리지 않으려고)
 * - 같은 부문을 다시 분석하면 새 줄 (예전 결과 보존, API 명세)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisService {

    private final UserRepository users;
    private final ResumeRepository resumes;
    private final AnalysisRepository analyses;
    private final AiAnalysisClient aiAnalysisClient;
    private final AnalysisSaveService saveService;

    public AnalysisSummaryResponse create(Long userId, Long positionId) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → /me 와 같이 401
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        String positionName = analyses.findActivePositionName(positionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.POSITION_NOT_FOUND));
        Long resumeId = users.findPrimaryResumeId(userId);
        if (resumeId == null) {
            throw new BusinessException(ErrorCode.NO_PRIMARY_RESUME);
        }
        // 이미지 공고처럼 본문을 못 나눈 공고는 부문만 있고 요건이 없다
        List<Line> requirements = analyses.findActiveRequirements(positionId);
        if (requirements.isEmpty()) {
            throw new BusinessException(ErrorCode.NO_REQUIREMENTS);
        }
        List<Line> resumeItems = analyses.findResumeItems(resumeId);
        if (resumeItems.isEmpty()) {
            throw new BusinessException(ErrorCode.NO_RESUME_ITEMS);
        }

        List<Verdict> verdicts = aiAnalysisClient.judge(new VerdictRequest(positionName, requirements, resumeItems));
        List<String> questions = interviewQuestions(positionName, requirements, resumeItems, verdicts);

        try {
            return saveService.save(userId, positionId, resumeId, requirements, verdicts, questions);
        } catch (DataIntegrityViolationException e) {
            // 판정을 기다리는 사이 그 이력서를 지웠으면 저장할 곳이 없다
            if (!resumes.existsById(resumeId)) {
                throw new BusinessException(ErrorCode.NO_PRIMARY_RESUME);
            }
            throw e;
        }
    }

    /** 내 분석 기록, 최근 것부터. positionId 를 주면 그 부문만 */
    public List<AnalysisSummaryResponse> list(Long userId, Long positionId) {
        return analyses.findSummaries(userId, positionId);
    }

    public AnalysisDetailResponse get(Long userId, Long analysisId) {
        Long ownerId = analyses.findOwnerId(analysisId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        OwnerCheck.validate(ownerId, userId);
        return analyses.findDetail(analysisId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    private List<String> interviewQuestions(String positionName, List<Line> requirements, List<Line> resumeItems,
                                            List<Verdict> verdicts) {
        Map<Long, Verdict> verdictOf = verdicts.stream()
                .collect(Collectors.toMap(Verdict::requirementId, Function.identity()));
        List<JudgedRequirement> judged = requirements.stream()
                .map(r -> new JudgedRequirement(r.type(), r.content(),
                        verdictOf.get(r.id()).verdict(), verdictOf.get(r.id()).reason()))
                .toList();
        try {
            return aiAnalysisClient.interviewQuestions(
                    new InterviewQuestionRequest(positionName, judged, resumeItems));
        } catch (BusinessException e) {
            log.warn("면접 질문을 못 만들어서 빈 목록으로 저장함 (부문 {})", positionName);
            return List.of();
        }
    }
}
