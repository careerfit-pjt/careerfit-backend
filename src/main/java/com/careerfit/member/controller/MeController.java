package com.careerfit.member.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.member.dto.UserResponse;
import com.careerfit.member.service.MeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MeController {

    private final MeService meService;

    @GetMapping("/me")
    public ApiResponse<UserResponse> me(@LoginUser Long userId) {
        return ApiResponse.of(meService.getMe(userId));
    }
}
