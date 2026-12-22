package com.careerfit.analysis.controller;

import java.util.List;

import com.careerfit.analysis.dto.AnalysisCreateRequest;
import com.careerfit.analysis.dto.AnalysisDetailResponse;
import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.analysis.service.AnalysisService;
import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 자세히 분석 실행 (6-02) · 결과 조회 (6-03). 로그인 필요 */
@RestController
@RequestMapping("/analyses")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;

    /** LLM 을 두 번(판정, 면접 질문) 부르므로 응답까지 수십 초 걸릴 수 있다 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AnalysisSummaryResponse> create(@LoginUser Long userId,
                                                       @Valid @RequestBody AnalysisCreateRequest request) {
        return ApiResponse.of(analysisService.create(userId, request.positionId()));
    }

    /** 내 분석 기록 (최근 것부터). ?position_id=55 면 그 부문만 */
    @GetMapping
    public ApiResponse<List<AnalysisSummaryResponse>> list(
            @LoginUser Long userId, @RequestParam(name = "position_id", required = false) Long positionId) {
        return ApiResponse.of(analysisService.list(userId, positionId));
    }

    @GetMapping("/{id}")
    public ApiResponse<AnalysisDetailResponse> get(@LoginUser Long userId, @PathVariable Long id) {
        return ApiResponse.of(analysisService.get(userId, id));
    }
}
