package com.careerfit.resume.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.resume.dto.PrimaryResumeRequest;
import com.careerfit.resume.dto.PrimaryResumeResponse;
import com.careerfit.resume.service.ResumeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 대표 이력서 지정 (2-09). 로그인 필요 */
@RestController
@RequiredArgsConstructor
public class PrimaryResumeController {

    private final ResumeService resumeService;

    @PutMapping("/me/primary-resume")
    public ApiResponse<PrimaryResumeResponse> setPrimary(@LoginUser Long userId,
                                                         @Valid @RequestBody PrimaryResumeRequest request) {
        return ApiResponse.of(new PrimaryResumeResponse(resumeService.setPrimary(userId, request.resumeId())));
    }
}
