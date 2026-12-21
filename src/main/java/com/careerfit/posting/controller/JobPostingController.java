package com.careerfit.posting.controller;

import java.util.List;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.global.response.PageResponse;
import com.careerfit.posting.dto.JobPostingDetailResponse;
import com.careerfit.posting.dto.JobPostingSearchCondition;
import com.careerfit.posting.dto.JobPostingSummaryResponse;
import com.careerfit.posting.service.JobPostingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /job-postings 공고 목록 · 검색 (2-10), GET /job-postings/{id} 공고 상세 (3-06).
 * 로그인 선택: 비로그인도 볼 수 있고(JOB-01), 로그인하면 is_scrapped 가 채워진다.
 */
@RestController
@RequiredArgsConstructor
public class JobPostingController {

    private final JobPostingService jobPostingService;

    /**
     * 배열 값은 쉼표로 보낸다: ?regions=101000,102000&roles=84 (같은 이름을 여러 번 보내도 됨)
     */
    @GetMapping("/job-postings")
    public PageResponse<JobPostingSummaryResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<String> regions,
            @RequestParam(required = false) List<String> roles,
            @RequestParam(required = false) String career,
            @RequestParam(name = "job_types", required = false) List<String> jobTypes,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @LoginUser(required = false) Long userId
    ) {
        JobPostingSearchCondition condition = JobPostingSearchCondition.of(
                q, regions, roles, career, jobTypes, status, sort, page, size);
        return jobPostingService.search(condition, userId);
    }

    /** 마감 공고도 404 가 아니라 status: closed 로 보여 준다 (스크랩 · 지원 기록에서 들어올 수 있음) */
    @GetMapping("/job-postings/{id}")
    public ApiResponse<JobPostingDetailResponse> get(@PathVariable Long id, @LoginUser(required = false) Long userId) {
        return ApiResponse.of(jobPostingService.get(id, userId));
    }
}
