package com.careerfit.member.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.member.dto.WithdrawRequest;
import com.careerfit.member.service.WithdrawService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** DELETE /me 회원 탈퇴 (2-04). 다른 /me API 와 따로 둬서 탈퇴만 이력서 파일 저장소를 쓴다 */
@RestController
@RequiredArgsConstructor
public class WithdrawController {

    private final WithdrawService withdrawService;

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@LoginUser Long userId, @Valid @RequestBody WithdrawRequest request) {
        withdrawService.withdraw(userId, request);
    }
}
