package com.careerfit.analysis.service;

import java.util.List;

import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.analysis.repository.AnalysisRepository;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 판정 결과(6-02)와 점수 · 면접 질문(6-03) 저장. analyses 1줄 + analysis_items 요건 수만큼을 한 트랜잭션으로 넣어서,
 * 도중에 실패하면 아무것도 남지 않는다 (판정이 일부만 있는 분석이 생기지 않음).
 */
@Service
@RequiredArgsConstructor
public class AnalysisSaveService {

    private final AnalysisRepository analyses;

    @Transactional
    public AnalysisSummaryResponse save(Long userId, Long positionId, Long resumeId, List<Line> requirements,
                                        List<Verdict> verdicts, List<String> interviewQuestions) {
        Long analysisId = analyses.insertAnalysis(userId, positionId, resumeId,
                AnalysisScore.of(requirements, verdicts), interviewQuestions);
        analyses.insertItems(analysisId, verdicts);
        return analyses.findSummary(analysisId).orElseThrow();
    }
}
