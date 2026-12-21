package com.careerfit.member.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.member.dto.AlertSettingsRequest;
import com.careerfit.member.dto.AlertSettingsResponse;
import com.careerfit.member.dto.NameChangeRequest;
import com.careerfit.member.dto.PasswordChangeRequest;
import com.careerfit.member.dto.UserResponse;
import com.careerfit.member.service.MeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MeController {

    private final MeService meService;

    @GetMapping("/me")
    public ApiResponse<UserResponse> me(@LoginUser Long userId) {
        return ApiResponse.of(meService.getMe(userId));
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@LoginUser Long userId, @Valid @RequestBody PasswordChangeRequest request) {
        meService.changePassword(userId, request);
    }

    @PatchMapping("/me")
    public ApiResponse<UserResponse> changeName(@LoginUser Long userId,
                                                @Valid @RequestBody NameChangeRequest request) {
        return ApiResponse.of(meService.changeName(userId, request));
    }

    @PatchMapping("/me/alert-settings")
    public ApiResponse<AlertSettingsResponse> changeAlertSettings(@LoginUser Long userId,
                                                                  @Valid @RequestBody AlertSettingsRequest request) {
        return ApiResponse.of(meService.changeAlertSettings(userId, request));
    }
}
