package com.careerfit.notification.controller;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.notification.dto.NotificationCountResponse;
import com.careerfit.notification.dto.NotificationListResponse;
import com.careerfit.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 알림 센터 (5-06). 셋 다 로그인 필요 */
@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    /** 🔔 숫자: 마지막으로 확인한 뒤 생긴 알림 수 */
    @GetMapping("/count")
    public ApiResponse<NotificationCountResponse> count(@LoginUser Long userId) {
        return ApiResponse.of(notificationService.count(userId));
    }

    /** 알림 센터 목록 (읽은 것 포함, is_new 로 구분) */
    @GetMapping
    public NotificationListResponse list(@LoginUser Long userId) {
        return notificationService.list(userId);
    }

    /** 모두 읽음 → 🔔 0 */
    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@LoginUser Long userId) {
        notificationService.readAll(userId);
    }
}
