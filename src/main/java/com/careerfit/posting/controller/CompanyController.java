package com.careerfit.posting.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.global.response.PageResponse;
import com.careerfit.posting.dto.CompanyDetailResponse;
import com.careerfit.posting.dto.CompanySearchCondition;
import com.careerfit.posting.dto.CompanySummaryResponse;
import com.careerfit.posting.service.JobPostingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 기업 목록 · 검색과 기업 페이지 (3-06). 비로그인도 볼 수 있다 */
@RestController
@RequiredArgsConstructor
public class CompanyController {

    private final JobPostingService jobPostingService;

    /** GET /companies?q=카카오&include_closed=false&page=1&size=20. 채용 중인 공고가 많은 순 */
    @GetMapping("/companies")
    public PageResponse<CompanySummaryResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(name = "include_closed", required = false) String includeClosed,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @LoginUser(required = false) Long userId
    ) {
        return jobPostingService.searchCompanies(CompanySearchCondition.of(q, includeClosed, page, size));
    }

    /** userId 는 안 쓰지만, @LoginUser(required = false) 가 있어야 비로그인이 통과된다 (AuthInterceptor) */
    @GetMapping("/companies/{id}")
    public ApiResponse<CompanyDetailResponse> get(@PathVariable Long id, @LoginUser(required = false) Long userId) {
        return ApiResponse.of(jobPostingService.getCompany(id));
    }
}
