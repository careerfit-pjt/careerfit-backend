package com.careerfit.analysis.service;

import java.util.List;

import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.analysis.repository.AnalysisRepository;
import com.careerfit.global.aiclient.AiAnalysisClient;
import com.careerfit.global.aiclient.dto.VerdictRequest;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.resume.repository.ResumeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 자세히 분석 실행 (6-02): 부문 요건과 대표 이력서 줄을 AI 서버로 보내 판정받고 저장한다.
 * - AI 서버 호출은 트랜잭션 밖에서 한다 (10~30초 기다리는 동안 DB 연결을 잡지 않으려고)
 * - 판정을 다 받은 뒤에만 저장하므로, 실패해서 다시 눌러도 앞의 실패는 줄을 남기지 않는다
 * - 같은 부문을 다시 분석하면 새 줄 (예전 결과 보존, API 명세)
 */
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

        try {
            return saveService.save(userId, positionId, resumeId, verdicts);
        } catch (DataIntegrityViolationException e) {
            // 판정을 기다리는 사이 그 이력서를 지웠으면 저장할 곳이 없다
            if (!resumes.existsById(resumeId)) {
                throw new BusinessException(ErrorCode.NO_PRIMARY_RESUME);
            }
            throw e;
        }
    }
}
