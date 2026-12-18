package com.careerfit.member.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.member.dto.LoginRequest;
import com.careerfit.member.dto.LoginResponse;
import com.careerfit.member.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/auth/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.of(authService.login(request));
    }

    /**
     * JWT라 서버에 지울 것이 없다. 화면이 토큰을 버린다 (API 명세).
     * 나중에 세션 · 토큰 차단 목록으로 바꿔도 화면 코드가 그대로이게 주소만 둔다.
     */
    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@LoginUser Long userId) {
    }
}
