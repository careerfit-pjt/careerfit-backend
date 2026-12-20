package com.careerfit.posting.service;

import java.util.List;

import com.careerfit.global.response.PageResponse;
import com.careerfit.posting.dto.JobPostingSearchCondition;
import com.careerfit.posting.dto.JobPostingSummaryResponse;
import com.careerfit.posting.repository.JobPostingQueryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 공고 목록 · 검색 (2-10) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobPostingService {

    private final JobPostingQueryRepository jobPostingQueryRepository;

    /** userId 는 비로그인이면 null */
    public PageResponse<JobPostingSummaryResponse> search(JobPostingSearchCondition condition, Long userId) {
        List<JobPostingSummaryResponse> postings = jobPostingQueryRepository.findPage(condition, userId);
        long total = jobPostingQueryRepository.count(condition);
        return PageResponse.of(postings, condition.page(), condition.size(), total);
    }
}
