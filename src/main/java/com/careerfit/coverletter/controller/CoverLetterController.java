package com.careerfit.coverletter.controller;

import com.careerfit.coverletter.dto.CoverLetterCreateRequest;
import com.careerfit.coverletter.dto.CoverLetterFeedbackResponse;
import com.careerfit.coverletter.dto.CoverLetterResponse;
import com.careerfit.coverletter.dto.CoverLetterSummaryResponse;
import com.careerfit.coverletter.dto.CoverLetterUpdateRequest;
import com.careerfit.coverletter.service.CoverLetterFeedbackService;
import com.careerfit.coverletter.service.CoverLetterService;
import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/cover-letters")
@RequiredArgsConstructor
public class CoverLetterController {

    private final CoverLetterService coverLetterService;
    private final CoverLetterFeedbackService coverLetterFeedbackService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CoverLetterResponse> create(@LoginUser Long userId,
                                                   @Valid @RequestBody CoverLetterCreateRequest request) {
        return ApiResponse.of(coverLetterService.create(userId, request));
    }

    @GetMapping
    public ApiResponse<List<CoverLetterSummaryResponse>> list(
            @LoginUser Long userId,
            @RequestParam(name = "job_posting_id", required = false) Long jobPostingId,
            @RequestParam(defaultValue = "false") boolean common) {
        return ApiResponse.of(coverLetterService.list(userId, jobPostingId, common));
    }

    @GetMapping("/{id}")
    public ApiResponse<CoverLetterResponse> get(@LoginUser Long userId, @PathVariable Long id) {
        return ApiResponse.of(coverLetterService.get(userId, id));
    }

    @PatchMapping("/{id}")
    public ApiResponse<CoverLetterResponse> update(@LoginUser Long userId, @PathVariable Long id,
                                                  @Valid @RequestBody CoverLetterUpdateRequest request) {
        return ApiResponse.of(coverLetterService.update(userId, id, request));
    }

    /** 첨삭 실행 (6-05). 본문 없음: 기준 부문은 서버가 고른다. 다시 부르면 덮어씀 */
    @PostMapping("/{id}/feedback")
    public ApiResponse<CoverLetterFeedbackResponse> feedback(@LoginUser Long userId, @PathVariable Long id) {
        return ApiResponse.of(coverLetterFeedbackService.feedback(userId, id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginUser Long userId, @PathVariable Long id) {
        coverLetterService.delete(userId, id);
    }
}
