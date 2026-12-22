package com.careerfit.analysis.controller;

import com.careerfit.analysis.dto.AnalysisCreateRequest;
import com.careerfit.analysis.dto.AnalysisSummaryResponse;
import com.careerfit.analysis.service.AnalysisService;
import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 자세히 분석 (6-02). 로그인 필요. LLM 을 부르므로 응답까지 10~30초 걸릴 수 있다 */
@RestController
@RequestMapping("/analyses")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AnalysisSummaryResponse> create(@LoginUser Long userId,
                                                       @Valid @RequestBody AnalysisCreateRequest request) {
        return ApiResponse.of(analysisService.create(userId, request.positionId()));
    }
}
