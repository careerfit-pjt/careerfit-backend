package com.careerfit.posting.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.posting.dto.CompanyDetailResponse;
import com.careerfit.posting.service.JobPostingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** GET /companies/{id} 기업 정보 + 그 기업의 공고 (3-06). 비로그인도 볼 수 있다 */
@RestController
@RequiredArgsConstructor
public class CompanyController {

    private final JobPostingService jobPostingService;

    /** userId 는 안 쓰지만, @LoginUser(required = false) 가 있어야 비로그인이 통과된다 (AuthInterceptor) */
    @GetMapping("/companies/{id}")
    public ApiResponse<CompanyDetailResponse> get(@PathVariable Long id, @LoginUser(required = false) Long userId) {
        return ApiResponse.of(jobPostingService.getCompany(id));
    }
}
