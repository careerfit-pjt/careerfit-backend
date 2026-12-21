package com.careerfit.member.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.dto.ProfileResponse;
import com.careerfit.member.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 가입 폼 (ONB-01 4단계, MY-01 수정) 조회 · 저장 (2-07). 누구 것인지는 토큰으로 안다.
 */
@RestController
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping("/me/profile")
    public ApiResponse<ProfileResponse> get(@LoginUser Long userId) {
        return ApiResponse.of(profileService.get(userId));
    }

    /** 처음 저장과 수정이 같은 주소 (없으면 만들고 있으면 고침) → 둘 다 200 */
    @PutMapping("/me/profile")
    public ApiResponse<ProfileResponse> put(@LoginUser Long userId, @RequestBody ProfileRequest request) {
        return ApiResponse.of(profileService.save(userId, request));
    }
}
