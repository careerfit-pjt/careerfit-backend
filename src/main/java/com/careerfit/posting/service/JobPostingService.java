package com.careerfit.posting.service;

import java.util.List;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.global.response.PageResponse;
import com.careerfit.posting.dto.CompanyDetailResponse;
import com.careerfit.posting.dto.CompanySearchCondition;
import com.careerfit.posting.dto.CompanySummaryResponse;
import com.careerfit.posting.dto.JobPostingDetailResponse;
import com.careerfit.posting.dto.JobPostingSearchCondition;
import com.careerfit.posting.dto.JobPostingSummaryResponse;
import com.careerfit.posting.repository.CompanyQueryRepository;
import com.careerfit.posting.repository.JobPostingQueryRepository;
import com.careerfit.posting.repository.PostingDetailQueryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 공고 목록 · 검색 (2-10), 공고 상세 · 기업 페이지 · 기업 목록 (3-06) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobPostingService {

    private final JobPostingQueryRepository jobPostingQueryRepository;
    private final PostingDetailQueryRepository postingDetailQueryRepository;
    private final CompanyQueryRepository companyQueryRepository;

    /** userId 는 비로그인이면 null */
    public PageResponse<JobPostingSummaryResponse> search(JobPostingSearchCondition condition, Long userId) {
        List<JobPostingSummaryResponse> postings = jobPostingQueryRepository.findPage(condition, userId);
        long total = jobPostingQueryRepository.count(condition);
        return PageResponse.of(postings, condition.page(), condition.size(), total);
    }

    /** 공고 상세 (3-06). userId 는 비로그인이면 null */
    public JobPostingDetailResponse get(Long id, Long userId) {
        return postingDetailQueryRepository.findPosting(id, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    /** 기업 페이지 (3-06) */
    public CompanyDetailResponse getCompany(Long id) {
        return postingDetailQueryRepository.findCompany(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    /** 기업 목록 · 검색 (3-06 기업 탐색) */
    public PageResponse<CompanySummaryResponse> searchCompanies(CompanySearchCondition condition) {
        List<CompanySummaryResponse> companies = companyQueryRepository.findPage(condition);
        long total = companyQueryRepository.count(condition);
        return PageResponse.of(companies, condition.page(), condition.size(), total);
    }
}
