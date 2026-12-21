package com.careerfit.activity.controller;

import java.util.List;

import com.careerfit.activity.dto.ScrapResponse;
import com.careerfit.activity.service.ScrapService;
import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 스크랩 (5-07). (회원, 공고)가 PK 라 주소도 공고 번호.
 * 담기는 여러 번 해도 결과가 같아서(멱등) PUT, 취소는 DELETE.
 */
@RestController
@RequestMapping("/scraps")
@RequiredArgsConstructor
public class ScrapController {

    private final ScrapService scrapService;

    @GetMapping
    public ApiResponse<List<ScrapResponse>> list(@LoginUser Long userId) {
        return ApiResponse.of(scrapService.list(userId));
    }

    @PutMapping("/{job_posting_id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@LoginUser Long userId, @PathVariable("job_posting_id") Long jobPostingId) {
        scrapService.add(userId, jobPostingId);
    }

    @DeleteMapping("/{job_posting_id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@LoginUser Long userId, @PathVariable("job_posting_id") Long jobPostingId) {
        scrapService.remove(userId, jobPostingId);
    }
}
