package com.careerfit.recommend.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.recommend.dto.RecommendationPageResponse;
import com.careerfit.recommend.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    /** 추천 목록 (5-02). 점수 높은 순, 마감 공고 · 숨긴 부문은 빠진다 */
    @GetMapping("/recommendations")
    public RecommendationPageResponse list(@LoginUser Long userId,
                                           @RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return recommendationService.list(userId, page, size);
    }
}
